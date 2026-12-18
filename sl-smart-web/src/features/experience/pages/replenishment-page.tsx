import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { ClipboardList, Truck } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Alert } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { inventoryApi, type ReplenishmentDrafts } from '@/features/inventory/api/inventory-api'
import { VariantSuppliersDialog } from '@/features/inventory/components/variant-suppliers-dialog'
import { formatMoney, formatQuantity } from '@/lib/format'
import { toastApiError } from '@/lib/toast-api-error'
import { experienceApi, experienceKeys, type ReplenishmentItem } from '../api/experience-api'

function itemName(item: ReplenishmentItem) {
  return `${item.productName}${item.variantName ? ` — ${item.variantName}` : ''}`
}

export function ReplenishmentPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canAdjust = can(PERMISSIONS.inventoryAdjust)
  const [editing, setEditing] = React.useState<{ variantId: string; name: string } | null>(null)
  const [result, setResult] = React.useState<ReplenishmentDrafts | null>(null)
  const query = useQuery({ queryKey: experienceKeys.replenishment, queryFn: experienceApi.replenishment })
  const drafts = useMutation({
    mutationFn: () => inventoryApi.createReplenishmentDrafts(),
    onSuccess: async (created) => {
      setResult(created)
      await queryClient.invalidateQueries({ queryKey: ['purchases'] })
      if (created.orders.length > 0) {
        toast.success(t('experience.draftsCreated', { count: created.orders.length }))
      } else {
        toast.message(t('experience.draftsNone'))
      }
    },
    onError: (error) => toastApiError(error),
  })

  const supplierText = (item: ReplenishmentItem) => {
    if (!item.supplierName) return t('experience.noSupplier')
    const packaging = item.purchaseUnit && item.purchaseFactor
      ? t('experience.packaging', {
          unit: t(`catalog.units.${item.purchaseUnit}`).toLowerCase(),
          factor: formatQuantity(item.purchaseFactor),
        })
      : null
    return [item.supplierName, item.supplierCode, packaging].filter(Boolean).join(' · ')
  }

  const columns: ColumnDef<ReplenishmentItem, unknown>[] = [
    { header: t('common.name'), cell: ({ row }) => itemName(row.original) },
    { header: t('experience.quantity'), cell: ({ row }) => formatQuantity(row.original.quantity) },
    { header: t('experience.minStock'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatQuantity(row.original.minStock) },
    { header: t('experience.suggested'), cell: ({ row }) => formatQuantity(row.original.suggested) },
    {
      header: t('experience.supplier'),
      cell: ({ row }) => (
        <span className={row.original.supplierName ? undefined : 'text-muted-foreground'}>
          {supplierText(row.original)}
          {row.original.lastCost != null ? (
            <span className="block text-xs text-muted-foreground">
              {t('inventory.variantSuppliers.lastCost', { cost: formatMoney(row.original.lastCost) })}
            </span>
          ) : null}
        </span>
      ),
    },
    {
      header: t('common.status'),
      meta: { hideBelow: 'lg' },
      cell: ({ row }) =>
        Number(row.original.quantity) <= Number(row.original.minStock) ? (
          <Badge variant="warning">{t('inventory.lowStock')}</Badge>
        ) : null,
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) =>
        canAdjust ? (
          <div className="flex justify-end">
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setEditing({ variantId: row.original.variantId, name: itemName(row.original) })}
              aria-label={t('experience.suppliersOf', { name: itemName(row.original) })}
            >
              <Truck aria-hidden="true" />
              {t('experience.suppliers')}
            </Button>
          </div>
        ) : null,
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('experience.replenishmentTitle')}
        description={t('experience.replenishmentDescription')}
        actions={
          canAdjust ? (
            <Button onClick={() => drafts.mutate()} loading={drafts.isPending} disabled={!query.data?.length}>
              <ClipboardList aria-hidden="true" />
              {t('experience.createDrafts')}
            </Button>
          ) : undefined
        }
      />
      {result ? (
        <Alert>
          <p className="font-medium">
            {result.orders.length > 0
              ? t('experience.draftsCreated', { count: result.orders.length })
              : t('experience.draftsNone')}
          </p>
          {result.orders.length > 0 ? (
            <p className="text-sm">
              {result.orders.map((order) => `${order.number} (${order.supplierName ?? ''})`).join(', ')} ·{' '}
              <Link to="/estoque/compras" className="underline underline-offset-4">
                {t('experience.openPurchases')}
              </Link>
            </p>
          ) : null}
          {result.skipped.length > 0 ? (
            <ul className="mt-2 list-disc pl-5 text-sm">
              {result.skipped.map((item) => (
                <li key={item.variantId}>
                  {item.displayName ?? item.variantId}: {item.reason}
                </li>
              ))}
            </ul>
          ) : null}
        </Alert>
      ) : null}
      {query.isError ? <QueryError error={query.error} onRetry={() => void query.refetch()} /> : (
        <DataTable
          columns={columns}
          data={query.data ?? []}
          getRowId={(row) => row.variantId}
          loading={query.isPending}
          emptyTitle={t('experience.replenishmentEmpty')}
          renderMobileCard={(item) => (
            <RecordCard title={itemName(item)}>
              <span>{t('experience.quantity')}: {formatQuantity(item.quantity)}</span>
              <span>{t('experience.suggested')}: {formatQuantity(item.suggested)}</span>
              <span>{t('experience.supplier')}: {supplierText(item)}</span>
              {Number(item.quantity) <= Number(item.minStock) ? <Badge variant="warning">{t('inventory.lowStock')}</Badge> : null}
              {canAdjust ? (
                <Button variant="outline" size="sm" onClick={() => setEditing({ variantId: item.variantId, name: itemName(item) })}>
                  <Truck aria-hidden="true" />
                  {t('experience.suppliers')}
                </Button>
              ) : null}
            </RecordCard>
          )}
          getRowClassName={(row) => (Number(row.quantity) <= Number(row.minStock) ? 'bg-warning-surface/70' : undefined)}
        />
      )}
      <VariantSuppliersDialog variant={editing} onOpenChange={(open) => !open && setEditing(null)} />
    </div>
  )
}
