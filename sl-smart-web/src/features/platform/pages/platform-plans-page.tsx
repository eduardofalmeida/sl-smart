import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { DataTable } from '@/components/data-table/data-table'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Skeleton } from '@/components/ui/skeleton'
import { Stat } from '@/components/ui/stat'
import { formatDateTime, formatMoney } from '@/lib/format'
import { billingApi, billingKeys, type Plan, type Subscription } from '../api/billing-api'
import { PlanFormSheet } from '../components/plan-form-sheet'
import { SubscriptionSheet } from '../components/subscription-sheet'
import { SubscriptionStatusBadge } from '../components/subscription-status'
import { enabledFeatures } from '../lib/subscription-read'

export function PlatformPlansPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [tab, setTab] = React.useState<'plans' | 'subscriptions'>('plans')
  const [planId, setPlanId] = React.useState<string | null>(null)
  const [creating, setCreating] = React.useState(false)
  const [subscriptionId, setSubscriptionId] = React.useState<string | null>(null)
  const [overdueOpen, setOverdueOpen] = React.useState(false)

  const plans = useQuery({ queryKey: billingKeys.plans, queryFn: billingApi.plans })
  const subscriptions = useQuery({ queryKey: billingKeys.subscriptions, queryFn: billingApi.subscriptions })
  const metrics = useQuery({ queryKey: billingKeys.metrics, queryFn: billingApi.metrics })

  const processOverdue = useMutation({
    mutationFn: billingApi.processOverdue,
    onSuccess: async (count) => {
      await queryClient.invalidateQueries({ queryKey: ['platform'] })
      toast.success(count > 0 ? t('billing.overdueProcessed', { count }) : t('billing.overdueNone'))
    },
  })

  const editing = plans.data?.find((plan) => plan.id === planId) ?? null
  const selected = subscriptions.data?.find((row) => row.id === subscriptionId) ?? null

  const planColumns: ColumnDef<Plan, unknown>[] = [
    {
      header: t('billing.plans'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.name}</span>
          <span className="text-xs text-muted-foreground">{row.original.code}</span>
        </div>
      ),
    },
    {
      header: t('billing.monthlyPrice'),
      accessorKey: 'monthlyPrice',
      cell: ({ row }) => <span className="tabular-nums">{formatMoney(row.original.monthlyPrice)}</span>,
    },
    {
      header: t('billing.yearlyPrice'),
      accessorKey: 'yearlyPrice',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => <span className="tabular-nums">{formatMoney(row.original.yearlyPrice)}</span>,
    },
    {
      header: t('billing.limits'),
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => (
        <span className="tabular-nums">
          {t('billing.limitsValue', { stores: row.original.maxStores, users: row.original.maxUsers })}
        </span>
      ),
    },
    {
      header: t('billing.featuresTitle'),
      meta: { hideBelow: 'xl' },
      cell: ({ row }) => {
        const features = enabledFeatures(row.original)
        return (
          <span className="text-sm text-muted-foreground">
            {features.length === 0 ? t('billing.flagsNone') : features.map((feature) => t(`billing.features.${feature}`)).join(', ')}
          </span>
        )
      },
    },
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

  const subscriptionColumns: ColumnDef<Subscription, unknown>[] = [
    {
      header: t('platform.company'),
      accessorKey: 'tenantName',
      cell: ({ row }) => <span className="font-medium">{row.original.tenantName}</span>,
    },
    { header: t('platform.plan'), accessorKey: 'plan.name', cell: ({ row }) => row.original.plan.name },
    {
      header: t('common.status'),
      accessorKey: 'status',
      cell: ({ row }) => <SubscriptionStatusBadge status={row.original.status} />,
    },
    {
      header: t('billing.cycle'),
      accessorKey: 'billingCycle',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => t(`billing.cycles.${row.original.billingCycle}`),
    },
    {
      header: t('billing.periodEnd'),
      accessorKey: 'currentPeriodEnd',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.currentPeriodEnd)}</span>,
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('billing.title')}
        description={t('billing.description')}
        actions={
          <Button variant="outline" onClick={() => setOverdueOpen(true)}>
            {t('billing.processOverdue')}
          </Button>
        }
      />

      {metrics.isPending ? (
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5" aria-busy="true">
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} className="h-24" />
          ))}
        </div>
      ) : metrics.isError ? (
        <QueryError error={metrics.error} onRetry={() => metrics.refetch()} retrying={metrics.isFetching} />
      ) : (
        <section className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5" aria-label={t('billing.mrr')}>
          <Stat label={t('billing.mrr')} value={formatMoney(metrics.data.mrr)} detail={t('billing.mrrHint')} emphasis />
          <Stat label={t('billing.companies')} value={String(metrics.data.companies)} />
          <Stat label={t('billing.active')} value={String(metrics.data.activeSubscriptions)} />
          <Stat label={t('billing.trial')} value={String(metrics.data.trialSubscriptions)} />
          <Stat label={t('billing.pastDue')} value={String(metrics.data.pastDueSubscriptions)} />
        </section>
      )}

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <SegmentedControl
          label={t('billing.title')}
          value={tab}
          onValueChange={setTab}
          options={[
            { value: 'plans', label: t('billing.plans') },
            { value: 'subscriptions', label: t('billing.subscriptions') },
          ]}
        />
        {tab === 'plans' ? (
          <Button onClick={() => setCreating(true)}>
            <Plus aria-hidden="true" />
            {t('billing.newPlan')}
          </Button>
        ) : null}
      </div>

      {tab === 'plans' &&
        (plans.isError ? (
          <QueryError error={plans.error} onRetry={() => plans.refetch()} retrying={plans.isFetching} />
        ) : (
          <DataTable
            columns={planColumns}
            data={plans.data ?? []}
            getRowId={(plan) => plan.id}
            loading={plans.isPending}
            emptyTitle={t('billing.emptyPlans')}
            onRowClick={(plan) => setPlanId(plan.id)}
            renderMobileCard={(plan) => (
              <div className="flex flex-col gap-1 p-4">
                <span className="font-medium">{plan.name}</span>
                <span className="text-xs text-muted-foreground">{plan.code}</span>
                <span className="text-sm tabular-nums">{formatMoney(plan.monthlyPrice)}</span>
              </div>
            )}
          />
        ))}

      {tab === 'subscriptions' &&
        (subscriptions.isError ? (
          <QueryError error={subscriptions.error} onRetry={() => subscriptions.refetch()} retrying={subscriptions.isFetching} />
        ) : (
          <DataTable
            columns={subscriptionColumns}
            data={subscriptions.data ?? []}
            getRowId={(row) => row.id}
            loading={subscriptions.isPending}
            emptyTitle={t('billing.emptySubscriptions')}
            onRowClick={(row) => setSubscriptionId(row.id)}
            renderMobileCard={(row) => (
              <div className="flex flex-col gap-1 p-4">
                <span className="font-medium">{row.tenantName}</span>
                <span className="text-sm text-muted-foreground">{row.plan.name}</span>
                <SubscriptionStatusBadge status={row.status} />
              </div>
            )}
          />
        ))}

      <PlanFormSheet plan={null} open={creating} onOpenChange={setCreating} />
      <PlanFormSheet
        plan={editing}
        open={editing != null}
        onOpenChange={(open) => {
          if (!open) setPlanId(null)
        }}
      />
      <SubscriptionSheet
        subscription={selected}
        plans={plans.data ?? []}
        open={selected != null}
        onOpenChange={(open) => {
          if (!open) setSubscriptionId(null)
        }}
      />
      <ConfirmDialog
        open={overdueOpen}
        onOpenChange={setOverdueOpen}
        title={t('billing.processOverdueTitle')}
        description={t('billing.processOverdueDescription')}
        confirmLabel={t('billing.processOverdue')}
        destructive
        onConfirm={async () => {
          await processOverdue.mutateAsync()
        }}
      />
    </div>
  )
}
