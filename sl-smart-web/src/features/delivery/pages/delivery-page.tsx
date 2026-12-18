import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { KanbanColumn } from '@/components/layout/kanban-column'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { NativeSelect } from '@/components/ui/native-select'
import { Skeleton } from '@/components/ui/skeleton'
import { useStoreRealtime } from '@/features/dining/hooks/use-store-realtime'
import { formatMoney } from '@/lib/format'
import { DeliveryMenuControls } from '../components/delivery-menu-controls'
import { DeliveryOrderTicket } from '../components/delivery-order-ticket'
import { StepBackDialog } from '../components/step-back-dialog'
import { PREVIOUS_STEP } from '../lib/delivery-steps'
import { deliveryApi, deliveryKeys, type DeliveryOrder, type DeliveryStatus } from '../api/delivery-api'

const COLUMNS: DeliveryStatus[] = [
  'NEW',
  'ACCEPTED',
  'PREPARING',
  'READY',
  'DISPATCHED',
  'DELIVERED',
  'REJECTED',
  'CANCELLED',
]

function beep() {
  const ctx = new AudioContext()
  const osc = ctx.createOscillator()
  const gain = ctx.createGain()
  osc.frequency.value = 880
  gain.gain.value = 0.05
  osc.connect(gain)
  gain.connect(ctx.destination)
  osc.start()
  osc.stop(ctx.currentTime + 0.2)
}

export function DeliveryPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const previousNew = React.useRef(0)
  const [printOrder, setPrintOrder] = React.useState<DeliveryOrder | null>(null)
  const [steppingBack, setSteppingBack] = React.useState<DeliveryOrder | null>(null)
  const orders = useQuery({
    queryKey: deliveryKeys.board,
    queryFn: () => deliveryApi.list(),
    refetchInterval: 5000,
  })
  const couriers = useQuery({ queryKey: deliveryKeys.couriers, queryFn: deliveryApi.couriers })
  const refresh = React.useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: deliveryKeys.board })
  }, [queryClient])
  useStoreRealtime('delivery', refresh)

  const rows = orders.data ?? []
  const incoming = rows.filter((order) => order.status === 'NEW').length
  React.useEffect(() => {
    if (incoming > previousNew.current) {
      try {
        beep()
      } catch {
        /* ignore */
      }
    }
    previousNew.current = incoming
  }, [incoming])

  const act = useMutation({
    mutationFn: async ({ id, action, courierId }: { id: string; action: string; courierId?: string }) => {
      if (action === 'accept') return deliveryApi.accept(id)
      if (action === 'reject') return deliveryApi.reject(id)
      if (action === 'preparing') return deliveryApi.preparing(id)
      if (action === 'ready') return deliveryApi.ready(id)
      if (action === 'dispatch') return deliveryApi.dispatch(id, courierId!)
      if (action === 'deliver') return deliveryApi.deliver(id)
      return deliveryApi.cancel(id)
    },
    onSuccess: refresh,
    onError: (error) => toastApiError(error),
  })

  const activeCouriers = (couriers.data ?? []).filter((row) => row.active)
  const columnLabel = (status: DeliveryStatus) => t(`delivery.board.${status}`)

  const print = (order: DeliveryOrder) => {
    setPrintOrder(order)
    requestAnimationFrame(() => window.print())
  }

  return (
    <div className="flex h-[calc(100dvh-5.5rem)] flex-col gap-4 lg:h-[calc(100dvh-6rem)]">
      {printOrder ? <DeliveryOrderTicket order={printOrder} /> : null}
      <StepBackDialog
        order={steppingBack}
        onOpenChange={(open) => !open && setSteppingBack(null)}
        onDone={refresh}
      />
      <PageHeader
        title={t('nav.delivery')}
        description={t('delivery.boardDescription')}
        actions={
          <>
            <DeliveryMenuControls variant="panel" />
            <Button asChild variant="outline">
              <Link to="/delivery/config">{t('delivery.configure')}</Link>
            </Button>
          </>
        }
      />
      {orders.isError ? <QueryError error={orders.error} onRetry={() => void orders.refetch()} /> : null}

      {orders.isPending ? (
        <div className="flex min-h-0 flex-1 gap-3 overflow-hidden" aria-busy="true" aria-label={t('common.loading')}>
          {COLUMNS.map((column) => (
            <Skeleton key={column} className="h-full w-64 shrink-0" />
          ))}
        </div>
      ) : null}

      {!orders.isPending && !orders.isError ? (
        <>
          <div
            className="flex min-h-0 flex-1 gap-3 overflow-x-auto overscroll-x-contain"
            aria-label={t('delivery.boardStatuses')}
          >
            {COLUMNS.map((column) => {
              const columnOrders = rows.filter((order) => order.status === column)
              return (
                <KanbanColumn
                  key={column}
                  className="w-72 shrink-0"
                  title={columnLabel(column)}
                  count={columnOrders.length}
                  empty={t('delivery.emptyColumn')}
                >
                  {columnOrders.map((order) => (
                    <OrderCard
                      key={order.id}
                      order={order}
                      couriers={activeCouriers}
                      pending={act.isPending}
                      onAction={(action, courierId) => act.mutate({ id: order.id, action, courierId })}
                      onPrint={() => print(order)}
                      onStepBack={() => setSteppingBack(order)}
                    />
                  ))}
                </KanbanColumn>
              )
            })}
          </div>
        </>
      ) : null}
    </div>
  )
}

function paymentSummary(
  order: DeliveryOrder,
  t: (key: string, options?: Record<string, string>) => string,
) {
  const lines = order.payments?.length
    ? order.payments
    : [{ kind: order.paymentKind, amount: order.total }]
  const text = lines
    .map((line) => `${t(`storefront.paymentKinds.${line.kind}`)} ${formatMoney(line.amount)}`)
    .join(' + ')
  if (order.changeFor) {
    return `${text} · ${t('storefront.changeLabel', { value: formatMoney(order.changeFor) })}`
  }
  return text
}

function OrderCard({
  order,
  couriers,
  pending,
  onAction,
  onPrint,
  onStepBack,
}: {
  order: DeliveryOrder
  couriers: Array<{ id: string; name: string }>
  pending: boolean
  onAction: (action: string, courierId?: string) => void
  onPrint: () => void
  onStepBack: () => void
}) {
  const { t } = useTranslation()
  const [courierId, setCourierId] = React.useState(couriers[0]?.id)
  return (
    <article className="rounded-lg border bg-card p-3">
      <div className="flex items-center justify-between gap-2">
        <strong>{order.number}</strong>
        <Badge>{order.fulfillment === 'PICKUP' ? t('delivery.pickup') : t('delivery.delivery')}</Badge>
      </div>
      <p className="text-sm">{order.customerName} · {order.customerPhone}</p>
      <p className="text-xs text-muted-foreground">{order.addressLine}</p>
      <ul className="mt-2 text-sm">
        {order.items.map((item) => (
          <li key={item.id}>{item.quantity} {item.displayName}</li>
        ))}
      </ul>
      <p className="mt-2 text-sm font-medium">{formatMoney(order.total)}</p>
      <p className="text-xs text-muted-foreground">{paymentSummary(order, t)}</p>
      <div className="mt-3 flex flex-col gap-2">
        {order.status === 'NEW' ? (
          <div className="flex gap-2">
            <Button size="lg" disabled={pending} onClick={() => onAction('accept')}>{t('delivery.accept')}</Button>
            <Button size="lg" variant="outline" disabled={pending} onClick={() => onAction('reject')}>{t('delivery.reject')}</Button>
          </div>
        ) : null}
        {order.status === 'ACCEPTED' ? (
          <Button size="lg" disabled={pending} onClick={() => onAction('preparing')}>{t('delivery.preparing')}</Button>
        ) : null}
        {order.status === 'PREPARING' ? (
          <Button size="lg" disabled={pending} onClick={() => onAction('ready')}>{t('delivery.ready')}</Button>
        ) : null}
        {order.status === 'READY' && order.fulfillment === 'DELIVERY' ? (
          <>
            <label className="text-xs" htmlFor={`courier-${order.id}`}>
              {t('delivery.courier')}
              <NativeSelect
                id={`courier-${order.id}`}
                className="mt-1"
                value={courierId}
                onChange={(event) => setCourierId(event.target.value)}
              >
                {couriers.map((courier) => (
                  <option key={courier.id} value={courier.id}>{courier.name}</option>
                ))}
              </NativeSelect>
            </label>
            <Button size="lg" disabled={pending || !courierId} onClick={() => onAction('dispatch', courierId)}>
              {t('delivery.dispatch')}
            </Button>
          </>
        ) : null}
        {order.status === 'READY' && order.fulfillment === 'PICKUP' ? (
          <Button size="lg" disabled={pending} onClick={() => onAction('deliver')}>{t('delivery.pickedUp')}</Button>
        ) : null}
        {order.status === 'DISPATCHED' ? (
          <Button size="lg" disabled={pending} onClick={() => onAction('deliver')}>{t('delivery.delivered')}</Button>
        ) : null}
        {PREVIOUS_STEP[order.status] ? (
          <Button
            size="lg"
            variant="outline"
            type="button"
            disabled={pending}
            aria-label={t('delivery.stepBackTo', {
              number: order.number,
              step: t(`delivery.board.${PREVIOUS_STEP[order.status]}`),
            })}
            onClick={onStepBack}
          >
            {t('delivery.stepBack')}
          </Button>
        ) : null}
        {['NEW', 'ACCEPTED', 'PREPARING', 'READY'].includes(order.status) ? (
          <Button size="lg" variant="ghost" disabled={pending} onClick={() => onAction('cancel')}>{t('delivery.cancel')}</Button>
        ) : null}
        <Button size="lg" variant="outline" type="button" onClick={onPrint}>
          {t('delivery.printTicket')}
        </Button>
      </div>
    </article>
  )
}
