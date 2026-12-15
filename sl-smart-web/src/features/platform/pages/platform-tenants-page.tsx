import * as React from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router-dom'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { FilterBar } from '@/components/data-table/filter-bar'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import type { Company } from '@/features/company/api/company-api'
import { formatCnpj, formatDateTime } from '@/lib/format'
import { billingApi, billingKeys } from '../api/billing-api'
import { platformApi, platformKeys } from '../api/platform-api'
import { OnboardingSheet } from '../components/onboarding-sheet'
import { SubscriptionStatusBadge } from '../components/subscription-status'

function StatusBadge({ status }: { status: Company['status'] }) {
  const { t } = useTranslation()
  return <Badge variant={status === 'ACTIVE' ? 'success' : 'warning'}>{t(`company.statuses.${status}`)}</Badge>
}

export function PlatformTenantsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [search, setSearch] = React.useState('')
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [onboarding, setOnboarding] = React.useState(false)

  const pageParams = { page, size }
  const subscriptions = useQuery({ queryKey: billingKeys.subscriptions, queryFn: billingApi.subscriptions })
  const planByTenant = new Map((subscriptions.data ?? []).map((row) => [row.tenantId, row]))
  const query = useQuery({
    queryKey: platformKeys.tenants(search, pageParams),
    queryFn: () => platformApi.tenants(search, pageParams),
    placeholderData: keepPreviousData,
  })

  const columns: ColumnDef<Company, unknown>[] = [
    {
      header: t('platform.company'),
      accessorKey: 'tradeName',
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.tradeName}</span>
          <span className="text-xs text-muted-foreground">{row.original.legalName}</span>
        </div>
      ),
    },
    { header: t('company.document'), accessorKey: 'document', cell: ({ row }) => <span className="tabular-nums">{formatCnpj(row.original.document)}</span> },
    { header: t('common.status'), accessorKey: 'status', cell: ({ row }) => <StatusBadge status={row.original.status} /> },
    {
      header: t('platform.plan'),
      cell: ({ row }) => {
        if (subscriptions.isPending) return <span className="text-muted-foreground">{t('common.loading')}</span>
        const subscription = planByTenant.get(row.original.id)
        if (!subscription) return <span className="text-muted-foreground">—</span>
        return (
          <div className="flex flex-col gap-1">
            <span>{subscription.plan.name}</span>
            <SubscriptionStatusBadge status={subscription.status} />
          </div>
        )
      },
    },
    {
      header: t('platform.createdAt'),
      accessorKey: 'createdAt',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.createdAt)}</span>,
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('platform.title')}
        description={t('platform.description')}
        actions={
          <Button onClick={() => setOnboarding(true)}>
            <Plus aria-hidden="true" />
            {t('platform.new')}
          </Button>
        }
      />
      <FilterBar
        search={search}
        onSearchChange={(value) => {
          setSearch(value)
          setPage(0)
        }}
        searchPlaceholder={t('platform.searchPlaceholder')}
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(company) => company.id}
          loading={query.isPending}
          emptyTitle={t('platform.empty')}
          onRowClick={(company) => navigate(`/plataforma/empresas/${company.id}`)}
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
          renderMobileCard={(company) => (
            <div className="flex flex-col gap-1 p-4">
              <span className="font-medium">{company.tradeName}</span>
              <span className="text-xs text-muted-foreground tabular-nums">{formatCnpj(company.document)}</span>
              <StatusBadge status={company.status} />
              <span className="text-sm">{planByTenant.get(company.id)?.plan.name ?? '—'}</span>
            </div>
          )}
        />
      )}
      <OnboardingSheet open={onboarding} onOpenChange={setOnboarding} />
    </div>
  )
}
