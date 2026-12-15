import * as React from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { catalogApi, catalogKeys, type AddonGroup } from '../api/catalog-api'
import { AddonFormSheet } from '../components/addon-form-sheet'
import { StatusBadge } from '../components/status-badge'

function AddonActions({
  group,
  canManage,
  onEdit,
  onToggle,
  onDelete,
}: {
  group: AddonGroup
  canManage: boolean
  onEdit: () => void
  onToggle: () => void
  onDelete: () => void
}) {
  const { t } = useTranslation()
  if (!canManage) return null
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: group.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {group.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {group.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onDelete}>
          <Trash2 aria-hidden="true" />
          {t('common.delete')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

export function AddonsPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.catalogManage)
  const query = useQuery({ queryKey: catalogKeys.addons, queryFn: catalogApi.listAddonGroups })
  const [editing, setEditing] = React.useState<{ group?: AddonGroup } | null>(null)
  const [toggling, setToggling] = React.useState<AddonGroup | null>(null)
  const [removing, setRemoving] = React.useState<AddonGroup | null>(null)

  const toggleStatus = async (group: AddonGroup) => {
    await (group.active ? catalogApi.deactivateAddonGroup(group.id) : catalogApi.activateAddonGroup(group.id))
    await queryClient.invalidateQueries({ queryKey: catalogKeys.addons })
    toast.success(group.active ? t('catalog.addons.deactivated') : t('catalog.addons.activated'))
  }

  const columns: ColumnDef<AddonGroup, unknown>[] = [
    { header: t('common.name'), accessorKey: 'name', cell: ({ row }) => <span className="font-medium">{row.original.name}</span> },
    {
      header: t('catalog.addons.selectRange'),
      cell: ({ row }) => `${row.original.minSelect}–${row.original.maxSelect}`,
    },
    {
      header: t('catalog.addons.options'),
      cell: ({ row }) =>
        t('catalog.addons.optionCount', { count: row.original.options.filter((option) => option.active).length }),
    },
    {
      header: t('catalog.products.title'),
      cell: ({ row }) => t('catalog.addons.usedBy', { count: row.original.productCount }),
    },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <AddonActions
            group={row.original}
            canManage={canManage}
            onEdit={() => setEditing({ group: row.original })}
            onToggle={() => setToggling(row.original)}
            onDelete={() => setRemoving(row.original)}
          />
        </div>
      ),
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('catalog.addons.title')}
        description={t('catalog.addons.description')}
        actions={
          canManage ? (
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('catalog.addons.new')}
            </Button>
          ) : undefined
        }
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data ?? []}
          getRowId={(group) => group.id}
          loading={query.isPending}
          emptyTitle={t('catalog.addons.empty')}
          renderMobileCard={(group) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{group.name}</span>
                <StatusBadge active={group.active} />
              </div>
              <AddonActions
                group={group}
                canManage={canManage}
                onEdit={() => setEditing({ group })}
                onToggle={() => setToggling(group)}
                onDelete={() => setRemoving(group)}
              />
            </div>
          )}
        />
      )}
      <AddonFormSheet open={editing !== null} onOpenChange={(open) => !open && setEditing(null)} group={editing?.group} />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('catalog.addons.deactivateTitle') : t('catalog.addons.activateTitle')}
        description={
          toggling?.active
            ? t('catalog.addons.deactivateDescription', { name: toggling.name })
            : t('catalog.addons.activateDescription', { name: toggling?.name ?? '' })
        }
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => !open && setRemoving(null)}
        title={t('catalog.addons.deleteTitle')}
        description={t('catalog.addons.deleteDescription', { name: removing?.name ?? '' })}
        destructive
        confirmLabel={t('common.delete')}
        onConfirm={() =>
          removing
            ? catalogApi.deleteAddonGroup(removing.id).then(async () => {
                await queryClient.invalidateQueries({ queryKey: catalogKeys.addons })
                toast.success(t('catalog.addons.deleted'))
              })
            : undefined
        }
      />
    </div>
  )
}
