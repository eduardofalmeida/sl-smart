import * as React from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Minus, Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router-dom'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import type { StoreItem } from '@/features/pos/api/pos-api'
import { ApiError } from '@/lib/api/api-error'
import { formatMoney } from '@/lib/format'
import { toastApiError } from '@/lib/toast-api-error'
import { experienceApi, experienceKeys, type KioskOrderPlaced } from '../api/experience-api'

interface CartLine {
  variantId: string
  displayName: string
  quantity: number
  price: number
}

/** Volta para o cardápio depois de mostrar o número, para o próximo cliente. */
const RESET_AFTER_MS = 20_000

/** Totem aberto pelo link do dispositivo, sem login (D-129). Pagamento no caixa. */
export function KioskLinkPage() {
  const { t } = useTranslation()
  const { token = '' } = useParams()
  const nameId = React.useId()
  const [guestName, setGuestName] = React.useState('')
  const [cart, setCart] = React.useState<CartLine[]>([])
  const [placed, setPlaced] = React.useState<KioskOrderPlaced | null>(null)
  const menu = useQuery({ queryKey: experienceKeys.kiosk(token), queryFn: () => experienceApi.kioskMenu(token), retry: false })
  const idempotencyKey = React.useRef(crypto.randomUUID())

  const change = (item: Pick<StoreItem, 'variantId' | 'displayName' | 'price'>, delta: number) => {
    setCart((current) => {
      const existing = current.find((line) => line.variantId === item.variantId)
      if (!existing) {
        return delta > 0 ? [...current, { variantId: item.variantId, displayName: item.displayName, quantity: 1, price: Number(item.price) }] : current
      }
      return current
        .map((line) => (line.variantId === item.variantId ? { ...line, quantity: line.quantity + delta } : line))
        .filter((line) => line.quantity > 0)
    })
  }

  const order = useMutation({
    mutationFn: () =>
      experienceApi.kioskOrder(token, {
        guestName: guestName.trim(),
        items: cart.map((line) => ({ variantId: line.variantId, quantity: String(line.quantity) })),
      }, idempotencyKey.current),
    onSuccess: (result) => {
      idempotencyKey.current = crypto.randomUUID()
      setCart([])
      setGuestName('')
      setPlaced(result)
    },
    onError: (error) => toastApiError(error),
  })

  React.useEffect(() => {
    if (!placed) return undefined
    const timer = window.setTimeout(() => setPlaced(null), RESET_AFTER_MS)
    return () => window.clearTimeout(timer)
  }, [placed])

  if (menu.isError) {
    if (menu.error instanceof ApiError && menu.error.status === 404) {
      return (
        <main className="flex min-h-dvh items-center justify-center p-6 text-center">
          <div className="grid gap-2">
            <h1 className="text-2xl font-semibold">{t('kiosk.unavailableTitle')}</h1>
            <p className="text-muted-foreground">{t('kiosk.unavailableDescription')}</p>
          </div>
        </main>
      )
    }
    return <QueryError error={menu.error} onRetry={() => void menu.refetch()} />
  }

  if (placed) {
    return (
      <main className="flex min-h-dvh items-center justify-center p-6 text-center" aria-live="polite">
        <div className="grid max-w-md gap-4">
          <p className="text-lg text-muted-foreground">{t('kiosk.thanks', { name: placed.guestName })}</p>
          <h1 className="text-5xl font-bold tracking-tight">{placed.number}</h1>
          <p className="text-xl">{t('kiosk.payAtCashier', { total: formatMoney(placed.total) })}</p>
          <Button size="lg" onClick={() => setPlaced(null)}>{t('kiosk.newOrder')}</Button>
        </div>
      </main>
    )
  }

  const items = menu.data?.items ?? []
  const groups = new Map<string, StoreItem[]>()
  for (const item of items) {
    const key = item.categoryName ?? t('kiosk.others')
    groups.set(key, [...(groups.get(key) ?? []), item])
  }
  const total = cart.reduce((sum, line) => sum + line.price * line.quantity, 0)

  return (
    <div className="mx-auto grid min-h-dvh max-w-6xl gap-4 p-4 lg:grid-cols-[1fr_22rem]">
      <main className="grid content-start gap-4">
        <header className="rounded-lg border bg-card p-4">
          <p className="text-sm text-muted-foreground">{menu.data?.deviceName}</p>
          <h1 className="text-2xl font-semibold tracking-tight">{menu.data?.storeName ?? t('kiosk.title')}</h1>
        </header>
        {menu.isPending ? <p className="text-muted-foreground">{t('common.loading')}</p> : null}
        {[...groups.entries()].map(([category, list]) => (
          <section key={category} className="grid gap-2">
            <h2 className="text-lg font-semibold">{category}</h2>
            <div className="grid gap-2 sm:grid-cols-2 xl:grid-cols-3">
              {list.map((item) => (
                <button
                  key={item.variantId}
                  type="button"
                  onClick={() => change(item, 1)}
                  className="flex min-h-20 items-center justify-between gap-3 rounded-lg border bg-card p-4 text-left focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  <span className="font-medium">{item.displayName}</span>
                  <span className="font-semibold tabular-nums">{formatMoney(item.price)}</span>
                </button>
              ))}
            </div>
          </section>
        ))}
      </main>
      <aside className="grid content-start gap-3 rounded-lg border bg-card p-4 lg:sticky lg:top-4 lg:self-start" aria-label={t('kiosk.cart')}>
        <h2 className="text-lg font-semibold">{t('kiosk.cart')}</h2>
        {cart.length === 0 ? <p className="text-sm text-muted-foreground">{t('kiosk.emptyCart')}</p> : (
          <ul className="grid gap-2">
            {cart.map((line) => (
              <li key={line.variantId} className="flex items-center justify-between gap-2">
                <span className="text-sm">{line.displayName}</span>
                <span className="flex items-center gap-1">
                  <Button variant="outline" size="icon-sm" aria-label={t('kiosk.less', { name: line.displayName })} onClick={() => change({ ...line, price: String(line.price) }, -1)}>
                    <Minus aria-hidden="true" />
                  </Button>
                  <span className="w-6 text-center tabular-nums" aria-label={t('kiosk.quantity', { count: line.quantity })}>{line.quantity}</span>
                  <Button variant="outline" size="icon-sm" aria-label={t('kiosk.more', { name: line.displayName })} onClick={() => change({ ...line, price: String(line.price) }, 1)}>
                    <Plus aria-hidden="true" />
                  </Button>
                </span>
              </li>
            ))}
          </ul>
        )}
        <p className="flex justify-between border-t pt-2 font-semibold">
          <span>{t('kiosk.total')}</span>
          <span className="tabular-nums">{formatMoney(total)}</span>
        </p>
        <div className="grid gap-1.5">
          <Label htmlFor={nameId}>{t('kiosk.yourName')}</Label>
          <Input id={nameId} value={guestName} maxLength={120} autoComplete="off" onChange={(event) => setGuestName(event.target.value)} />
        </div>
        <Button size="lg" disabled={!cart.length || !guestName.trim()} loading={order.isPending} onClick={() => order.mutate()}>
          {t('kiosk.placeOrder')}
        </Button>
        <p className="text-xs text-muted-foreground">{t('kiosk.payHint')}</p>
      </aside>
    </div>
  )
}
