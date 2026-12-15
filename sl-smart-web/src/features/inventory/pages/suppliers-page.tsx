import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ActiveStatusFilter } from '@/components/data-table/active-status-filter'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { formatCnpj } from '@/lib/format'
import { StatusBadge } from '@/features/catalog/components/status-badge'
import { inventoryApi, inventoryKeys, type Supplier } from '../api/inventory-api'
import { SupplierFormSheet } from '../components/supplier-form-sheet'

export function SuppliersPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canAdjust = can(PERMISSIONS.inventoryAdjust)
  const [search, setSearch] = React.useState('')
  const [active, setActive] = React.useState<boolean | undefined>()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [editing, setEditing] = React.useState<{ supplier?: Supplier } | null>(null)
  const [toggling, setToggling] = React.useState<Supplier | null>(null)
  const pageParams = { page, size, sort: 'name,asc' }
  const query = useQuery({
    queryKey: inventoryKeys.suppliers(search, active === undefined ? undefined : String(active), pageParams),
    queryFn: () => inventoryApi.listSuppliers(search, active, pageParams),
    placeholderData: keepPreviousData,
  })

  function supplierActions(supplier: Supplier) {
    if (!canAdjust) return null
    return (
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: supplier.name })}>
            <MoreHorizontal aria-hidden="true" />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end">
          <DropdownMenuItem onSelect={() => setEditing({ supplier })}>
            <Pencil aria-hidden="true" />
            {t('common.edit')}
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => setToggling(supplier)}>
            {supplier.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
            {supplier.active ? t('common.deactivate') : t('common.activate')}
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    )
  }

  const columns: ColumnDef<Supplier, unknown>[] = [
    { header: t('common.name'), accessorKey: 'name' },
    { header: t('company.document'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatCnpj(row.original.document) || '—' },
    { header: t('common.phone'), accessorKey: 'phone', meta: { hideBelow: 'lg' } },
    { header: t('common.status'), cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => <div className="flex justify-end">{supplierActions(row.original)}</div>,
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('inventory.suppliers.title')}
        description={t('inventory.suppliers.description')}
        actions={
          canAdjust ? (
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('inventory.suppliers.new')}
            </Button>
          ) : null
        }
      />
      <FilterBar
        search={search}
        onSearchChange={(value) => {
          setSearch(value)
          setPage(0)
        }}
        searchPlaceholder={t('inventory.suppliers.searchPlaceholder')}
        onClear={
          search || active !== undefined
            ? () => {
                setSearch('')
                setActive(undefined)
                setPage(0)
              }
            : undefined
        }
      >
        <ActiveStatusFilter value={active} onChange={(value) => { setActive(value); setPage(0) }} />
      </FilterBar>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('inventory.suppliers.empty')}
          emptyAction={
            canAdjust ? (
              <Button onClick={() => setEditing({})}>
                <Plus aria-hidden="true" />
                {t('inventory.suppliers.new')}
              </Button>
            ) : undefined
          }
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(supplier) => (
            <RecordCard title={supplier.name} action={supplierActions(supplier)}>
              <span>{supplier.phone || '—'}</span>
              <StatusBadge active={supplier.active} />
            </RecordCard>
          )}
        />
      )}
      <SupplierFormSheet
        open={!!editing}
        onOpenChange={(open) => !open && setEditing(null)}
        supplier={editing?.supplier}
      />
      <ConfirmDialog
        open={!!toggling}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('inventory.suppliers.deactivateTitle') : t('inventory.suppliers.activateTitle')}
        description={
          toggling?.active
            ? t('inventory.suppliers.deactivateDescription', { name: toggling.name })
            : t('inventory.suppliers.activateDescription', { name: toggling?.name })
        }
        onConfirm={async () => {
          if (!toggling) return
          await (toggling.active ? inventoryApi.deactivateSupplier(toggling.id) : inventoryApi.activateSupplier(toggling.id))
          await queryClient.invalidateQueries({ queryKey: ['suppliers'] })
          toast.success(toggling.active ? t('inventory.suppliers.deactivated') : t('inventory.suppliers.activated'))
        }}
      />
    </div>
  )
}
