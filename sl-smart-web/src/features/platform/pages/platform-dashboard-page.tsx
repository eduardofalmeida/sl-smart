import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { SectionHeading } from '@/components/layout/section-heading'
import { Skeleton } from '@/components/ui/skeleton'
import { Stat } from '@/components/ui/stat'
import { formatDateTime, formatMoney } from '@/lib/format'
import { billingApi, billingKeys, type SubscriptionStatus } from '../api/billing-api'
import { SubscriptionStatusBadge } from '../components/subscription-status'
import { subscriptionDueAt } from '../lib/subscription-read'

const STATUS_ORDER: SubscriptionStatus[] = ['ACTIVE', 'TRIAL', 'PAST_DUE', 'CANCELLED']

export function PlatformDashboardPage() {
  const { t } = useTranslation()
  const metrics = useQuery({ queryKey: billingKeys.metrics, queryFn: billingApi.metrics })
  const subscriptions = useQuery({ queryKey: billingKeys.subscriptions, queryFn: billingApi.subscriptions })

  const counts = STATUS_ORDER.map((status) => ({
    status,
    count: (subscriptions.data ?? []).filter((row) => row.status === status).length,
  }))
  const peak = Math.max(...counts.map((row) => row.count), 1)
  const upcoming = (subscriptions.data ?? [])
    .flatMap((row) => {
      const due = subscriptionDueAt(row)
      return due ? [{ row, due }] : []
    })
    .sort((left, right) => left.due.localeCompare(right.due))
    .slice(0, 8)

  return (
    <div className="grid gap-8">
      <PageHeader title={t('platform.homeTitle')} description={t('platform.homeDescription')} />

      {metrics.isPending ? (
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5" aria-busy="true">
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} className="h-24" />
          ))}
        </div>
      ) : metrics.isError ? (
        <QueryError error={metrics.error} onRetry={() => metrics.refetch()} retrying={metrics.isFetching} />
      ) : (
        <section className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5" aria-label={t('platform.homeTitle')}>
          <Stat label={t('billing.mrr')} value={formatMoney(metrics.data.mrr)} detail={t('billing.mrrHint')} emphasis />
          <Stat label={t('billing.companies')} value={String(metrics.data.companies)} />
          <Stat label={t('billing.active')} value={String(metrics.data.activeSubscriptions)} />
          <Stat label={t('billing.trial')} value={String(metrics.data.trialSubscriptions)} />
          <Stat label={t('billing.pastDue')} value={String(metrics.data.pastDueSubscriptions)} />
        </section>
      )}

      <section className="grid gap-3" aria-labelledby="platform-composition">
        <SectionHeading id="platform-composition" title={t('platform.composition')} description={t('platform.compositionHint')} />
        {subscriptions.isPending ? (
          <Skeleton className="h-28" />
        ) : subscriptions.isError ? (
          <QueryError error={subscriptions.error} onRetry={() => subscriptions.refetch()} retrying={subscriptions.isFetching} />
        ) : (
          <ul className="grid gap-3">
            {counts.map((row) => (
              <li key={row.status} className="grid gap-1">
                <div className="flex items-baseline justify-between gap-3 text-sm">
                  <span>{t(`billing.statuses.${row.status}`)}</span>
                  <span className="tabular-nums text-muted-foreground">{row.count}</span>
                </div>
                <div className="h-2 overflow-hidden rounded-full bg-muted" aria-hidden="true">
                  <div className="h-full rounded-full bg-primary" style={{ width: `${Math.round((row.count / peak) * 100)}%` }} />
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="platform-upcoming">
        <SectionHeading id="platform-upcoming" title={t('platform.upcoming')} description={t('platform.upcomingHint')} />
        {subscriptions.isSuccess && upcoming.length === 0 ? (
          <p className="text-sm text-muted-foreground">{t('platform.upcomingEmpty')}</p>
        ) : null}
        {subscriptions.isSuccess && upcoming.length > 0 ? (
          <ul className="divide-y overflow-hidden rounded-lg border bg-card">
            {upcoming.map(({ row, due }) => (
              <li key={row.id}>
                <Link
                  to={`/plataforma/empresas/${row.tenantId}`}
                  className="flex flex-col gap-1 px-4 py-3 text-sm hover:bg-accent sm:flex-row sm:items-center sm:justify-between"
                >
                  <span className="font-medium">{row.tenantName}</span>
                  <span className="flex flex-wrap items-center gap-2 text-muted-foreground">
                    <span>{row.plan.name}</span>
                    <SubscriptionStatusBadge status={row.status} />
                    <span className="tabular-nums">{formatDateTime(due)}</span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        ) : null}
      </section>
    </div>
  )
}
