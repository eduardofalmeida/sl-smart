import * as React from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ActiveStatusFilter } from '@/components/data-table/active-status-filter'
import { DataTable } from '@/components/data-table/data-table'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { PERMISSIONS } from '@/features/auth/types'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { refreshSellableCatalog } from '@/features/pos/api/pos-api'
import { catalogApi, catalogKeys, type Category } from '../api/catalog-api'
import { CategoryFormSheet } from '../components/category-form-sheet'
import { StatusBadge } from '../components/status-badge'

function CategoryActions({
  category,
  canManage,
  onEdit,
  onToggle,
  onDelete,
}: {
  category: Category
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
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: category.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {category.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {category.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onDelete}>
          <Trash2 aria-hidden="true" />
          {t('common.delete')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function sortTree(categories: Category[]): Category[] {
  const roots = categories.filter((category) => !category.parentId).sort((a, b) => a.sortOrder - b.sortOrder || a.name.localeCompare(b.name))
  const children = (parentId: string) =>
    categories.filter((category) => category.parentId === parentId).sort((a, b) => a.sortOrder - b.sortOrder || a.name.localeCompare(b.name))
  return roots.flatMap((root) => [root, ...children(root.id)])
}

export function CategoriesPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.catalogManage)
  const query = useQuery({ queryKey: catalogKeys.categories, queryFn: catalogApi.listCategories })
  const [search, setSearch] = React.useState('')
  const [active, setActive] = React.useState<boolean | undefined>()
  const [editing, setEditing] = React.useState<{ category?: Category } | null>(null)
  const [toggling, setToggling] = React.useState<Category | null>(null)
  const [removing, setRemoving] = React.useState<Category | null>(null)
  const queryText = search.trim().toLocaleLowerCase('pt-BR')
  const rows = sortTree(query.data ?? []).filter((category) => {
    if (active !== undefined && category.active !== active) return false
    if (!queryText) return true
    return category.name.toLocaleLowerCase('pt-BR').includes(queryText)
  })

  const toggleStatus = async (category: Category) => {
    await (category.active ? catalogApi.deactivateCategory(category.id) : catalogApi.activateCategory(category.id))
    await queryClient.invalidateQueries({ queryKey: catalogKeys.categories })
    await refreshSellableCatalog(queryClient)
    toast.success(category.active ? t('catalog.categories.deactivated') : t('catalog.categories.activated'))
  }

  const columns: ColumnDef<Category, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <span className={row.original.parentId ? 'pl-6' : 'font-medium'}>
          {row.original.parentId ? `↳ ${row.original.name}` : row.original.name}
        </span>
      ),
    },
    { header: t('catalog.products.title'), accessorKey: 'productCount' },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <CategoryActions
            category={row.original}
            canManage={canManage}
            onEdit={() => setEditing({ category: row.original })}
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
        title={t('catalog.categories.title')}
        description={t('catalog.categories.description')}
        actions={
          canManage ? (
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('catalog.categories.new')}
            </Button>
          ) : undefined
        }
      />
      <FilterBar
        search={search}
        onSearchChange={setSearch}
        searchPlaceholder={t('catalog.categories.searchPlaceholder')}
        onClear={
          search || active !== undefined
            ? () => {
                setSearch('')
                setActive(undefined)
              }
            : undefined
        }
      >
        <ActiveStatusFilter value={active} onChange={setActive} />
      </FilterBar>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={rows}
          getRowId={(category) => category.id}
          loading={query.isPending}
          emptyTitle={search || active !== undefined ? t('catalog.categories.noResults') : t('catalog.categories.empty')}
          renderMobileCard={(category) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{category.name}</span>
                <StatusBadge active={category.active} />
              </div>
              <CategoryActions
                category={category}
                canManage={canManage}
                onEdit={() => setEditing({ category })}
                onToggle={() => setToggling(category)}
                onDelete={() => setRemoving(category)}
              />
            </div>
          )}
        />
      )}
      <CategoryFormSheet
        open={editing !== null}
        onOpenChange={(open) => !open && setEditing(null)}
        category={editing?.category}
        parents={query.data ?? []}
      />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('catalog.categories.deactivateTitle') : t('catalog.categories.activateTitle')}
        description={
          toggling?.active
            ? t('catalog.categories.deactivateDescription', { name: toggling.name })
            : t('catalog.categories.activateDescription', { name: toggling?.name ?? '' })
        }
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => !open && setRemoving(null)}
        title={t('catalog.categories.deleteTitle')}
        description={t('catalog.categories.deleteDescription', { name: removing?.name ?? '' })}
        destructive
        confirmLabel={t('common.delete')}
        onConfirm={() =>
          removing
            ? catalogApi.deleteCategory(removing.id).then(async () => {
                await queryClient.invalidateQueries({ queryKey: catalogKeys.categories })
                toast.success(t('catalog.categories.deleted'))
              })
            : undefined
        }
      />
    </div>
  )
}
