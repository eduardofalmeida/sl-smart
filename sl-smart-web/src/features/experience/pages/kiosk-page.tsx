import * as React from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { formatMoney } from '@/lib/format'
import { useMediaQuery } from '@/lib/use-media-query'
import { posApi, posKeys, type StoreItem } from '@/features/pos/api/pos-api'
import { isOfflinePayment } from '@/features/offline/api/offline-api'

export function KioskPage() {
  const { t } = useTranslation()
  const [cart, setCart] = React.useState<Array<{ variantId: string; displayName: string; quantity: number; price: number }>>([])
  const context = useQuery({ queryKey: posKeys.context, queryFn: posApi.context })
  const items = useQuery({
    queryKey: posKeys.items('', undefined),
    queryFn: () => posApi.listItems('', undefined, { page: 0, size: 40 }),
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const session = context.data?.session
  const methods = (context.data?.paymentMethods ?? []).filter(isOfflinePayment)
  const total = cart.reduce((sum, line) => sum + line.price * line.quantity, 0)
  const quantity = cart.reduce((sum, line) => sum + line.quantity, 0)
  const wide = useMediaQuery('(min-width: 768px)')

  const add = (item: StoreItem) => {
    setCart((current) => {
      const existing = current.find((line) => line.variantId === item.variantId)
      if (existing) return current.map((line) => line.variantId === item.variantId ? { ...line, quantity: line.quantity + 1 } : line)
      return [...current, { variantId: item.variantId, displayName: item.displayName, quantity: 1, price: Number(item.price) }]
    })
  }

  const pay = useMutation({
    mutationFn: () => {
      const method = methods[0]
      if (!method) throw new Error(t('experience.kioskNoCash'))
      return posApi.createSale({
        items: cart.map((line) => ({ variantId: line.variantId, quantity: String(line.quantity) })),
        payments: [{ paymentMethodId: method.id, amount: total.toFixed(2), receivedAmount: total.toFixed(2) }],
      }, crypto.randomUUID())
    },
    onSuccess: (sale) => {
      setCart([])
      toast.success(`${t('pos.completed')} ${sale.number}`)
    },
    onError: (error) => toastApiError(error),
  })

  if (context.isError) return <QueryError error={context.error} onRetry={() => void context.refetch()} />

  return (
    <div className={`flex min-h-dvh flex-col gap-4 bg-background p-4 ${wide ? '' : 'pb-28'}`}>
      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-semibold tracking-tight">{t('experience.kioskTitle')}</h1>
        <Button asChild variant="outline"><Link to="/pdv">{t('experience.backPos')}</Link></Button>
      </div>
      {!session ? <Alert variant="warning">{t('pos.noSession')}</Alert> : null}
      <div className={`grid flex-1 gap-4 ${wide ? 'grid-cols-[minmax(0,2fr)_minmax(18rem,1fr)]' : ''}`}>
        <div className="grid grid-cols-2 gap-3 md:grid-cols-3">
          {(items.data?.content ?? []).map((item) => (
            <button
              key={item.variantId}
              type="button"
              disabled={!session}
              onClick={() => add(item)}
              className="flex min-h-32 flex-col justify-between rounded-lg border bg-card p-4 text-left text-lg font-medium disabled:opacity-50"
            >
              <span className="line-clamp-3">{item.displayName}</span>
              <span className="mt-3 text-xl font-semibold tabular-nums">{formatMoney(item.price)}</span>
            </button>
          ))}
        </div>
        {wide ? (
        <aside className="rounded-lg border p-4">
          <h2 className="text-xl font-semibold">{t('pos.cart')}</h2>
          <ul className="mt-3 space-y-2 text-lg">
            {cart.map((line) => (
              <li key={line.variantId}>{line.quantity}× {line.displayName}</li>
            ))}
          </ul>
          <p className="mt-4 text-2xl font-bold">{formatMoney(total.toFixed(2))}</p>
          <Button className="mt-4 w-full" size="lg" disabled={!session || !cart.length || pay.isPending} onClick={() => pay.mutate()}>
            {t('experience.kioskPay')}
          </Button>
        </aside>
        ) : null}
      </div>
      {wide ? null : (
        <div className="fixed inset-x-0 bottom-0 z-30 flex items-center gap-3 border-t bg-card p-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]">
          <div className="min-w-0 flex-1">
            <p className="text-sm text-muted-foreground">{t('pos.cart')} ({quantity})</p>
            <p className="text-2xl font-semibold tabular-nums">{formatMoney(total.toFixed(2))}</p>
          </div>
          <Button size="touch" disabled={!session || !cart.length || pay.isPending} onClick={() => pay.mutate()}>
            {t('experience.kioskPay')}
          </Button>
        </div>
      )}
    </div>
  )
}
