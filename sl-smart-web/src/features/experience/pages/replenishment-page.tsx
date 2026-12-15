import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { useTranslation } from 'react-i18next'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { formatQuantity } from '@/lib/format'
import { experienceApi, experienceKeys, type ReplenishmentItem } from '../api/experience-api'

export function ReplenishmentPage() {
  const { t } = useTranslation()
  const query = useQuery({ queryKey: experienceKeys.replenishment, queryFn: experienceApi.replenishment })
  const columns: ColumnDef<ReplenishmentItem, unknown>[] = [
    {
      header: t('common.name'),
      cell: ({ row }) => `${row.original.productName}${row.original.variantName ? ` — ${row.original.variantName}` : ''}`,
    },
    { header: t('experience.quantity'), cell: ({ row }) => formatQuantity(row.original.quantity) },
    { header: t('experience.minStock'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatQuantity(row.original.minStock) },
    { header: t('experience.suggested'), cell: ({ row }) => formatQuantity(row.original.suggested) },
    {
      header: t('common.status'),
      cell: ({ row }) =>
        Number(row.original.quantity) <= Number(row.original.minStock) ? (
          <Badge variant="warning">{t('inventory.lowStock')}</Badge>
        ) : null,
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('experience.replenishmentTitle')} description={t('experience.replenishmentDescription')} />
      {query.isError ? <QueryError error={query.error} onRetry={() => void query.refetch()} /> : (
        <DataTable
          columns={columns}
          data={query.data ?? []}
          getRowId={(row) => row.variantId}
          loading={query.isPending}
          emptyTitle={t('experience.replenishmentEmpty')}
          renderMobileCard={(item) => (
            <RecordCard title={`${item.productName}${item.variantName ? ` — ${item.variantName}` : ''}`}>
              <span>{t('experience.quantity')}: {formatQuantity(item.quantity)}</span>
              <span>{t('experience.suggested')}: {formatQuantity(item.suggested)}</span>
              {Number(item.quantity) <= Number(item.minStock) ? <Badge variant="warning">{t('inventory.lowStock')}</Badge> : null}
            </RecordCard>
          )}
          getRowClassName={(row) => (Number(row.quantity) <= Number(row.minStock) ? 'bg-warning-surface/70' : undefined)}
        />
      )}
    </div>
  )
}
