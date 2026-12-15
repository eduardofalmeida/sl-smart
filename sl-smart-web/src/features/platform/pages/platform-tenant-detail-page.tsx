import type { ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router-dom'
import { DataTable } from '@/components/data-table/data-table'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { SectionHeading } from '@/components/layout/section-heading'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Badge } from '@/components/ui/badge'
import { Stat } from '@/components/ui/stat'
import type { Company } from '@/features/company/api/company-api'
import type { Address } from '@/features/stores/api/stores-api'
import { formatCnpj, formatDateTime, formatMoney, maskPhone } from '@/lib/format'
import { billingApi, billingKeys } from '../api/billing-api'
import { platformApi, platformKeys, type PlatformAuditEntry, type PlatformStoreSummary, type PlatformUserSummary } from '../api/platform-api'
import { CompanyEditSheet } from '../components/company-edit-sheet'
import { SubscriptionStatusBadge } from '../components/subscription-status'
import { enabledFeatures } from '../lib/subscription-read'

function formatAddress(address: Address | undefined): string {
  if (!address) return ''
  const street = [address.street, address.number].filter(Boolean).join(', ')
  const place = [address.district, address.city, address.state].filter(Boolean).join(' · ')
  return [street, address.complement, place, address.zipCode].filter(Boolean).join(' — ')
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-1">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="text-sm">{children}</dd>
    </div>
  )
}

function CompanyFacts({ company }: { company: Company }) {
  const { t } = useTranslation()
  const address = formatAddress(company.address)
  return (
    <dl className="grid gap-4 rounded-lg border bg-card p-4 sm:grid-cols-2">
      <Fact label={t('company.legalName')}>{company.legalName}</Fact>
      <Fact label={t('company.document')}>
        <span className="tabular-nums">{formatCnpj(company.document)}</span>
      </Fact>
      <Fact label={t('common.status')}>
        <Badge variant={company.status === 'ACTIVE' ? 'success' : 'warning'}>{t(`company.statuses.${company.status}`)}</Badge>
      </Fact>
      <Fact label={t('common.email')}>{company.email || '—'}</Fact>
      <Fact label={t('common.phone')}>{company.phone ? maskPhone(company.phone) : '—'}</Fact>
      <Fact label={t('common.timezone')}>{company.timezone}</Fact>
      <Fact label={t('company.currency')}>{company.currency}</Fact>
      <Fact label={t('platform.locale')}>{company.locale}</Fact>
      <Fact label={t('platform.address')}>{address || '—'}</Fact>
      <Fact label={t('platform.createdAt')}>
        <span className="tabular-nums">{formatDateTime(company.createdAt)}</span>
      </Fact>
      <Fact label={t('platform.updatedAt')}>
        <span className="tabular-nums">{formatDateTime(company.updatedAt)}</span>
      </Fact>
    </dl>
  )
}

export function PlatformTenantDetailPage() {
  const { t } = useTranslation()
  const { tenantId = '' } = useParams()
  const [editing, setEditing] = useState(false)
  const [historyPage, setHistoryPage] = useState(0)
  const [historySize, setHistorySize] = useState(10)
  const enabled = Boolean(tenantId)
  const company = useQuery({
    queryKey: platformKeys.tenant(tenantId),
    queryFn: () => platformApi.tenant(tenantId),
    enabled,
  })
  const stores = useQuery({
    queryKey: platformKeys.stores(tenantId),
    queryFn: () => platformApi.stores(tenantId),
    enabled,
  })
  const users = useQuery({
    queryKey: platformKeys.users(tenantId),
    queryFn: () => platformApi.users(tenantId),
    enabled,
  })
  const usage = useQuery({
    queryKey: platformKeys.usage(tenantId),
    queryFn: () => platformApi.usage(tenantId),
    enabled,
  })
  const historyParams = { page: historyPage, size: historySize, sort: 'createdAt,desc' }
  const history = useQuery({
    queryKey: platformKeys.history(tenantId, historyParams),
    queryFn: () => platformApi.history(tenantId, historyParams),
    enabled,
  })
  const subscriptions = useQuery({ queryKey: billingKeys.subscriptions, queryFn: billingApi.subscriptions })
  const subscription = subscriptions.data?.find((row) => row.tenantId === company.data?.id)

  return (
    <div className="grid gap-8">
      <div className="grid gap-3">
        <Button variant="link" className="h-auto justify-start px-0" asChild>
          <Link to="/plataforma/empresas">{t('platform.backToList')}</Link>
        </Button>
        {company.isPending ? (
          <Skeleton className="h-10 w-64" />
        ) : company.data ? (
          <PageHeader
            title={company.data.tradeName}
            description={t('platform.detailDescription')}
            actions={
              <Button type="button" onClick={() => setEditing(true)}>
                {t('platform.editCompany')}
              </Button>
            }
          />
        ) : null}
      </div>

      {company.isError ? (
        <QueryError error={company.error} onRetry={() => company.refetch()} retrying={company.isFetching} />
      ) : company.isPending ? (
        <Skeleton className="h-48" />
      ) : company.data ? (
        <CompanyFacts company={company.data} />
      ) : null}

      <section className="grid gap-3" aria-labelledby="platform-tenant-plan">
        <SectionHeading id="platform-tenant-plan" title={t('platform.plan')} description={t('billing.featuresHint')} />
        {subscriptions.isError ? (
          <QueryError error={subscriptions.error} onRetry={() => subscriptions.refetch()} retrying={subscriptions.isFetching} />
        ) : subscriptions.isPending || company.isPending ? (
          <Skeleton className="h-28" />
        ) : !subscription ? (
          <p className="text-sm text-muted-foreground">{t('platform.noPlan')}</p>
        ) : (
          <dl className="grid gap-4 rounded-lg border bg-card p-4 sm:grid-cols-2">
            <Fact label={t('billing.plans')}>
              {subscription.plan.name} · {subscription.plan.code}
            </Fact>
            <Fact label={t('common.status')}>
              <SubscriptionStatusBadge status={subscription.status} />
            </Fact>
            <Fact label={t('billing.cycle')}>{t(`billing.cycles.${subscription.billingCycle}`)}</Fact>
            <Fact label={t('billing.monthlyPrice')}>
              <span className="tabular-nums">{formatMoney(subscription.plan.monthlyPrice)}</span>
            </Fact>
            <Fact label={t('billing.yearlyPrice')}>
              <span className="tabular-nums">{formatMoney(subscription.plan.yearlyPrice)}</span>
            </Fact>
            <Fact label={t('billing.limits')}>
              {t('billing.limitsValue', { stores: subscription.plan.maxStores, users: subscription.plan.maxUsers })}
            </Fact>
            <Fact label={t('billing.featuresTitle')}>
              {enabledFeatures(subscription.plan).length === 0
                ? t('billing.flagsNone')
                : enabledFeatures(subscription.plan)
                    .map((feature) => t(`billing.features.${feature}`))
                    .join(', ')}
            </Fact>
            <Fact label={t('billing.trialEnds')}>
              <span className="tabular-nums">{formatDateTime(subscription.trialEndsAt) || '—'}</span>
            </Fact>
            <Fact label={t('billing.period')}>
              <span className="tabular-nums">
                {t('billing.periodRange', {
                  start: formatDateTime(subscription.currentPeriodStart),
                  end: formatDateTime(subscription.currentPeriodEnd),
                })}
              </span>
            </Fact>
          </dl>
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="platform-tenant-usage">
        <SectionHeading id="platform-tenant-usage" title={t('platform.usage')} description={t('platform.usageHint')} />
        {usage.isError ? (
          <QueryError error={usage.error} onRetry={() => usage.refetch()} retrying={usage.isFetching} />
        ) : usage.isPending ? (
          <Skeleton className="h-24" />
        ) : (
          <div className="grid gap-3 sm:grid-cols-3">
            <Stat
              label={t('platform.activeStores')}
              value={String(usage.data.activeStores)}
              detail={
                usage.data.maxStores == null
                  ? t('platform.usageNoCeiling')
                  : t('platform.usageCeiling', { max: usage.data.maxStores })
              }
            />
            <Stat
              label={t('platform.activeUsers')}
              value={String(usage.data.activeUsers)}
              detail={
                usage.data.maxUsers == null
                  ? t('platform.usageNoCeiling')
                  : t('platform.usageCeiling', { max: usage.data.maxUsers })
              }
            />
            <Stat
              label={t('platform.plan')}
              value={
                usage.data.subscriptionStatus
                  ? t(`billing.statuses.${usage.data.subscriptionStatus}`)
                  : t('platform.noSubscription')
              }
            />
          </div>
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="platform-tenant-stores">
        <SectionHeading id="platform-tenant-stores" title={t('nav.stores')} />
        {stores.isError ? (
          <QueryError error={stores.error} onRetry={() => stores.refetch()} retrying={stores.isFetching} />
        ) : (
          <DataTable
            columns={storeColumns(t)}
            data={stores.data ?? []}
            getRowId={(row) => row.id}
            loading={stores.isPending}
            emptyTitle={t('platform.storesEmpty')}
          />
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="platform-tenant-users">
        <SectionHeading id="platform-tenant-users" title={t('nav.users')} description={t('platform.usersHint')} />
        {users.isError ? (
          <QueryError error={users.error} onRetry={() => users.refetch()} retrying={users.isFetching} />
        ) : (
          <DataTable
            columns={userColumns(t)}
            data={users.data ?? []}
            getRowId={(row) => row.id}
            loading={users.isPending}
            emptyTitle={t('platform.usersEmpty')}
          />
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="platform-tenant-history">
        <SectionHeading id="platform-tenant-history" title={t('platform.history')} description={t('platform.historyHint')} />
        {history.isError ? (
          <QueryError error={history.error} onRetry={() => history.refetch()} retrying={history.isFetching} />
        ) : (
          <DataTable
            columns={historyColumns(t)}
            data={history.data?.content ?? []}
            getRowId={(row) => row.id}
            loading={history.isPending}
            emptyTitle={t('platform.historyEmpty')}
            pagination={{
              page: historyPage,
              pageSize: historySize,
              totalElements: history.data?.totalElements ?? 0,
              onPageChange: setHistoryPage,
              onPageSizeChange: (next) => {
                setHistorySize(next)
                setHistoryPage(0)
              },
            }}
          />
        )}
      </section>

      {company.data ? (
        <CompanyEditSheet key={company.data.version} company={company.data} open={editing} onOpenChange={setEditing} />
      ) : null}
    </div>
  )
}

function storeColumns(t: (key: string) => string): ColumnDef<PlatformStoreSummary, unknown>[] {
  return [
    { header: t('common.name'), accessorKey: 'name' },
    { header: t('stores.type'), accessorKey: 'type', cell: ({ row }) => t(`stores.types.${row.original.type}`) },
    {
      header: t('common.status'),
      accessorKey: 'active',
      cell: ({ row }) => (
        <Badge variant={row.original.active ? 'success' : 'secondary'}>
          {row.original.active ? t('common.active') : t('common.inactive')}
        </Badge>
      ),
    },
  ]
}

function userColumns(t: (key: string, options?: Record<string, unknown>) => string): ColumnDef<PlatformUserSummary, unknown>[] {
  return [
    { header: t('users.fullName'), accessorKey: 'fullName' },
    { header: t('common.email'), accessorKey: 'email' },
    {
      header: t('users.roles'),
      accessorKey: 'roles',
      cell: ({ row }) => row.original.roles.map((role) => t(`auth.roles.${role}`, { defaultValue: role })).join(', '),
    },
    {
      header: t('common.status'),
      accessorKey: 'status',
      cell: ({ row }) => (
        <Badge variant={row.original.status === 'ACTIVE' ? 'success' : 'secondary'}>
          {row.original.status === 'ACTIVE' ? t('common.active') : t('common.inactive')}
        </Badge>
      ),
    },
    {
      header: t('users.lastLogin'),
      accessorKey: 'lastLoginAt',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.lastLoginAt) || t('users.neverLoggedIn')}</span>,
    },
  ]
}

function historyColumns(t: (key: string, options?: Record<string, unknown>) => string): ColumnDef<PlatformAuditEntry, unknown>[] {
  return [
    {
      header: t('audit.date'),
      accessorKey: 'createdAt',
      cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.createdAt)}</span>,
    },
    {
      header: t('audit.action'),
      accessorKey: 'action',
      cell: ({ row }) => (
        <Badge variant="secondary">{t(`audit.actions.${row.original.action}`, { defaultValue: row.original.action })}</Badge>
      ),
    },
    {
      header: t('audit.actor'),
      accessorKey: 'actorEmail',
      cell: ({ row }) =>
        row.original.actorEmail ?? t(`audit.actorTypes.${row.original.actorType}`, { defaultValue: row.original.actorType }),
    },
  ]
}
