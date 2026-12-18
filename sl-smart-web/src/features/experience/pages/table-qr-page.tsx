import * as React from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatMoney } from '@/lib/format'
import type { StoreItem } from '@/features/pos/api/pos-api'
import { experienceApi, experienceKeys } from '../api/experience-api'

interface CartLine {
  variantId: string
  displayName: string
  quantity: number
  price: string
}

export function TableQrPage() {
  const { t } = useTranslation()
  const { token = '' } = useParams()
  const [guestName, setGuestName] = React.useState('')
  const [cart, setCart] = React.useState<CartLine[]>([])
  const [tabNumber, setTabNumber] = React.useState<string | null>(null)
  const table = useQuery({ queryKey: experienceKeys.table(token), queryFn: () => experienceApi.publicTable(token) })

  const add = (item: StoreItem) => {
    setCart((current) => {
      const existing = current.find((line) => line.variantId === item.variantId)
      if (existing) {
        return current.map((line) => line.variantId === item.variantId ? { ...line, quantity: line.quantity + 1 } : line)
      }
      return [...current, { variantId: item.variantId, displayName: item.displayName, quantity: 1, price: String(item.price) }]
    })
  }

  const idempotencyKey = React.useRef(crypto.randomUUID())
  const order = useMutation({
    mutationFn: () => experienceApi.publicOrder(token, {
      guestName: guestName.trim(),
      items: cart.map((line) => ({ variantId: line.variantId, quantity: String(line.quantity) })),
    }, idempotencyKey.current),
    onSuccess: (tab) => {
      idempotencyKey.current = crypto.randomUUID()
      setCart([])
      setTabNumber(tab.number)
      toast.success(t('experience.orderSent', { number: tab.number }))
    },
    onError: (error) => toastApiError(error),
  })

  if (table.isError) return <QueryError error={table.error} onRetry={() => void table.refetch()} />

  return (
    <div className="mx-auto flex min-h-dvh max-w-3xl flex-col gap-4 p-4">
      <header className="rounded-lg border bg-card p-4">
        <p className="text-sm text-muted-foreground">{table.data?.storeName}</p>
        <h1 className="text-2xl font-semibold tracking-tight">{table.data?.tableName ?? t('experience.tableMenu')}</h1>
        {tabNumber ? <p className="text-sm">{t('experience.tabNumber', { number: tabNumber })}</p> : null}
      </header>
      <div className="grid gap-2">
        {(table.data?.menu ?? []).map((item) => (
          <button
            key={item.variantId}
            type="button"
            onClick={() => add(item)}
            className="flex items-center justify-between gap-3 rounded-lg border bg-card px-3 py-3 text-left"
          >
            <span className="font-medium">{item.displayName}</span>
            <span className="font-semibold tabular-nums">{formatMoney(item.price)}</span>
          </button>
        ))}
      </div>
      <section className="rounded-lg border p-3">
        <h2 className="font-semibold">{t('experience.yourOrder')}</h2>
        {cart.length === 0 ? <p className="text-sm text-muted-foreground">{t('experience.noItems')}</p> : (
          <ul className="mt-2 text-sm">
            {cart.map((line) => (
              <li key={line.variantId}>{line.quantity}× {line.displayName}</li>
            ))}
          </ul>
        )}
        <div className="mt-3 grid gap-1.5">
          <Label htmlFor="guest">{t('experience.yourName')}</Label>
          <Input
            id="guest"
            value={guestName}
            required
            maxLength={120}
            aria-describedby="guest-hint"
            onChange={(event) => setGuestName(event.target.value)}
          />
          <p id="guest-hint" className="text-xs text-muted-foreground">{t('experience.yourNameHint')}</p>
        </div>
        <Button className="mt-3" disabled={!cart.length || !guestName.trim() || order.isPending} onClick={() => order.mutate()}>
          {t('experience.sendOrder')}
        </Button>
      </section>
    </div>
  )
}
