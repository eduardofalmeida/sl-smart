import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { NativeSelect } from '@/components/ui/native-select'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { formatDateTime, formatMoney } from '@/lib/format'
import { billingApi, billingKeys, type BillingCycle, type Plan, type Subscription } from '../api/billing-api'
import { cycleAmount } from '../lib/subscription-read'
import { PaymentStatusBadge, SubscriptionStatusBadge } from './subscription-status'

type Pending =
  | { kind: 'payment' }
  | { kind: 'delinquent' }
  | { kind: 'reactivate' }
  | { kind: 'change'; planId: string; cycle: BillingCycle }

function SubscriptionPanel({ subscription, plans }: { subscription: Subscription; plans: Plan[] }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [planId, setPlanId] = React.useState(subscription.plan.id)
  const [cycle, setCycle] = React.useState<BillingCycle>(subscription.billingCycle)
  const [pending, setPending] = React.useState<Pending | null>(null)

  const payments = useQuery({
    queryKey: billingKeys.payments(subscription.id),
    queryFn: () => billingApi.payments(subscription.id),
  })

  const refresh = async (message: string) => {
    await queryClient.invalidateQueries({ queryKey: ['platform'] })
    toast.success(message)
  }

  const recordPayment = useMutation({
    mutationFn: (row: Subscription) => billingApi.recordPayment(row.id, cycleAmount(row), true, 'MANUAL'),
    onSuccess: () => refresh(t('billing.paymentRecorded')),
  })
  const changePlan = useMutation({
    mutationFn: (action: { id: string; planId: string; cycle: BillingCycle }) =>
      billingApi.changePlan(action.id, action.planId, action.cycle),
    onSuccess: () => refresh(t('billing.planChanged')),
  })
  const markDelinquent = useMutation({
    mutationFn: billingApi.markDelinquent,
    onSuccess: () => refresh(t('billing.suspended')),
  })
  const reactivate = useMutation({
    mutationFn: billingApi.reactivate,
    onSuccess: () => refresh(t('billing.reactivated')),
  })

  const options = plans.some((plan) => plan.id === subscription.plan.id) ? plans : [subscription.plan, ...plans]
  const nextPlan = options.find((plan) => plan.id === planId)
  const unchanged = planId === subscription.plan.id && cycle === subscription.billingCycle

  const confirm = async () => {
    if (!pending) return
    if (pending.kind === 'payment') await recordPayment.mutateAsync(subscription)
    if (pending.kind === 'delinquent') await markDelinquent.mutateAsync(subscription.id)
    if (pending.kind === 'reactivate') await reactivate.mutateAsync(subscription.id)
    if (pending.kind === 'change') {
      await changePlan.mutateAsync({ id: subscription.id, planId: pending.planId, cycle: pending.cycle })
    }
  }

  return (
    <>
      <SheetHeader>
        <SheetTitle>{subscription.tenantName}</SheetTitle>
        <SheetDescription>
          {subscription.plan.name} · {t(`billing.cycles.${subscription.billingCycle}`)}
        </SheetDescription>
      </SheetHeader>
      <SheetBody className="grid gap-6">
                <dl className="grid gap-3 sm:grid-cols-2">
                  <div>
                    <dt className="text-sm text-muted-foreground">{t('common.status')}</dt>
                    <dd className="mt-1">
                      <SubscriptionStatusBadge status={subscription.status} />
                    </dd>
                  </div>
                  <div>
                    <dt className="text-sm text-muted-foreground">{t('billing.trialEnds')}</dt>
                    <dd className="mt-1 text-sm tabular-nums">{formatDateTime(subscription.trialEndsAt) || '—'}</dd>
                  </div>
                  <div className="sm:col-span-2">
                    <dt className="text-sm text-muted-foreground">{t('billing.period')}</dt>
                    <dd className="mt-1 text-sm tabular-nums">
                      {t('billing.periodRange', {
                        start: formatDateTime(subscription.currentPeriodStart),
                        end: formatDateTime(subscription.currentPeriodEnd),
                      })}
                    </dd>
                  </div>
                </dl>

                <div className="grid gap-3 sm:grid-cols-2">
                  <label htmlFor="subscription-plan" className="grid gap-2 text-sm">
                    <span>{t('billing.changePlan')}</span>
                    <NativeSelect id="subscription-plan" value={planId} onChange={(event) => setPlanId(event.target.value)}>
                      {options.map((plan) => (
                        <option key={plan.id} value={plan.id}>
                          {plan.name}
                          {plan.active ? '' : ` (${t('common.inactive')})`}
                        </option>
                      ))}
                    </NativeSelect>
                  </label>
                  <label htmlFor="subscription-cycle" className="grid gap-2 text-sm">
                    <span>{t('billing.cycle')}</span>
                    <NativeSelect
                      id="subscription-cycle"
                      value={cycle}
                      onChange={(event) => setCycle(event.target.value as BillingCycle)}
                    >
                      <option value="MONTHLY">{t('billing.cycles.MONTHLY')}</option>
                      <option value="YEARLY">{t('billing.cycles.YEARLY')}</option>
                    </NativeSelect>
                  </label>
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button type="button" disabled={unchanged || !planId} onClick={() => setPending({ kind: 'change', planId, cycle })}>
                    {t('billing.changePlan')}
                  </Button>
                  <Button type="button" variant="outline" onClick={() => setPending({ kind: 'payment' })}>
                    {t('billing.recordPayment')}
                  </Button>
                  <Button type="button" variant="outline" onClick={() => setPending({ kind: 'delinquent' })}>
                    {t('billing.markDelinquent')}
                  </Button>
                  <Button type="button" variant="outline" onClick={() => setPending({ kind: 'reactivate' })}>
                    {t('billing.reactivate')}
                  </Button>
                </div>

                <section className="grid gap-3">
                  <h3 className="text-base font-semibold">{t('billing.payments')}</h3>
                  {payments.isError ? (
                    <QueryError error={payments.error} onRetry={() => payments.refetch()} retrying={payments.isFetching} />
                  ) : payments.isPending ? (
                    <p className="text-sm text-muted-foreground">{t('common.loading')}</p>
                  ) : payments.data.length === 0 ? (
                    <p className="text-sm text-muted-foreground">{t('billing.paymentsEmpty')}</p>
                  ) : (
                    <ul className="divide-y overflow-hidden rounded-lg border">
                      {payments.data.map((payment) => (
                        <li key={payment.id} className="grid gap-1 px-3 py-2 text-sm sm:grid-cols-[1fr_auto] sm:items-center">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-medium tabular-nums">{formatMoney(payment.amount)}</span>
                            <PaymentStatusBadge status={payment.status} />
                          </div>
                          <p className="text-muted-foreground tabular-nums">
                            {t('billing.paymentWhen', {
                              due: formatDateTime(payment.dueAt),
                              paid: formatDateTime(payment.paidAt) || '—',
                            })}
                            {payment.reference ? ` · ${payment.reference}` : ''}
                          </p>
                        </li>
                      ))}
                    </ul>
                  )}
        </section>
      </SheetBody>
      <ConfirmDialog
        open={pending != null}
        onOpenChange={(next) => {
          if (!next) setPending(null)
        }}
        title={
          pending?.kind === 'payment'
            ? t('billing.recordPaymentTitle')
            : pending?.kind === 'delinquent'
              ? t('billing.markDelinquentTitle')
              : pending?.kind === 'reactivate'
                ? t('billing.reactivateTitle')
                : t('billing.changePlanTitle')
        }
        description={
          pending?.kind === 'payment'
            ? t('billing.recordPaymentDescription', { amount: formatMoney(cycleAmount(subscription)), company: subscription.tenantName })
            : pending?.kind === 'delinquent'
              ? t('billing.markDelinquentDescription', { company: subscription.tenantName })
              : pending?.kind === 'reactivate'
                ? t('billing.reactivateDescription', { company: subscription.tenantName })
                : pending?.kind === 'change'
                  ? t('billing.changePlanDescription', {
                      company: subscription.tenantName,
                      plan: nextPlan?.name ?? '',
                      cycle: t(`billing.cycles.${pending.cycle}`),
                    })
                  : undefined
        }
        confirmLabel={
          pending?.kind === 'payment'
            ? t('billing.recordPayment')
            : pending?.kind === 'delinquent'
              ? t('billing.markDelinquent')
              : pending?.kind === 'reactivate'
                ? t('billing.reactivate')
                : t('billing.changePlan')
        }
        destructive={pending?.kind === 'delinquent'}
        onConfirm={confirm}
      />
    </>
  )
}

export function SubscriptionSheet({
  subscription,
  plans,
  open,
  onOpenChange,
}: {
  subscription: Subscription | null
  plans: Plan[]
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="xl" closeLabel={t('common.close')}>
        {subscription ? <SubscriptionPanel key={subscription.id} subscription={subscription} plans={plans} /> : null}
      </SheetContent>
    </Sheet>
  )
}
