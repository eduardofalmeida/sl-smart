import * as React from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { authKeys } from '@/features/auth/api/auth-api'
import { formatCnpj } from '@/lib/format'
import { storeKeys, storesApi, type Store } from '../api/stores-api'
import { StoreFormSheet } from '../components/store-form-sheet'

function StoreActions({ store, onEdit, onToggle }: { store: Store; onEdit: () => void; onToggle: () => void }) {
  const { t } = useTranslation()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: store.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {store.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {store.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function StatusBadge({ active }: { active: boolean }) {
  const { t } = useTranslation()
  return <Badge variant={active ? 'success' : 'secondary'}>{active ? t('common.active') : t('common.inactive')}</Badge>
}

export function StoresPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: storeKeys.all, queryFn: storesApi.list })
  const [editing, setEditing] = React.useState<{ store?: Store } | null>(null)
  const [toggling, setToggling] = React.useState<Store | null>(null)

  const toggleStatus = async (store: Store) => {
    await (store.active ? storesApi.deactivate(store.id) : storesApi.activate(store.id))
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: storeKeys.all }),
      queryClient.invalidateQueries({ queryKey: authKeys.me }),
    ])
    toast.success(store.active ? t('stores.deactivated') : t('stores.activated'))
  }

  const columns: ColumnDef<Store, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.name}</span>
          <span className="text-xs text-muted-foreground">/{row.original.slug}</span>
        </div>
      ),
    },
    { header: t('stores.type'), accessorKey: 'type', cell: ({ row }) => t(`stores.types.${row.original.type}`) },
    { header: t('stores.document'), accessorKey: 'document', cell: ({ row }) => formatCnpj(row.original.document) || '—' },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <StoreActions
            store={row.original}
            onEdit={() => setEditing({ store: row.original })}
            onToggle={() => setToggling(row.original)}
          />
        </div>
      ),
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('stores.title')}
        description={t('stores.description')}
        actions={
          <Button onClick={() => setEditing({})}>
            <Plus aria-hidden="true" />
            {t('stores.new')}
          </Button>
        }
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data ?? []}
          getRowId={(store) => store.id}
          loading={query.isPending}
          emptyTitle={t('stores.empty')}
          renderMobileCard={(store) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{store.name}</span>
                <span className="text-xs text-muted-foreground">{t(`stores.types.${store.type}`)}</span>
                <StatusBadge active={store.active} />
              </div>
              <StoreActions store={store} onEdit={() => setEditing({ store })} onToggle={() => setToggling(store)} />
            </div>
          )}
        />
      )}
      <StoreFormSheet open={editing !== null} onOpenChange={(open) => !open && setEditing(null)} store={editing?.store} />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('stores.deactivateTitle') : t('stores.activateTitle')}
        description={
          toggling?.active
            ? t('stores.deactivateDescription', { name: toggling.name })
            : t('stores.activateDescription', { name: toggling?.name ?? '' })
        }
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
    </div>
  )
}
