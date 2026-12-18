import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { formatMoney } from '@/lib/format'
import { useMediaQuery } from '@/lib/use-media-query'
import { posApi, posKeys, type AddonGroup, type StoreItem } from '@/features/pos/api/pos-api'
import { AddonDialog } from '@/features/pos/components/addon-dialog'
import { CategoryFilter } from '@/features/pos/components/category-filter'
import { ProductTile } from '@/features/pos/components/product-tile'
import { addonSelection, lineAmount, sameAddonIds, visibleAddonGroups } from '@/features/pos/pos-catalog'
import { isOfflinePayment } from '@/features/offline/api/offline-api'

interface KioskLine {
  key: string
  variantId: string
  displayName: string
  quantity: number
  price: number
  addonIds: string[]
  addonUnit: number
  addonNames: string[]
}

export function KioskPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [cart, setCart] = React.useState<KioskLine[]>([])
  const [categoryId, setCategoryId] = React.useState<string>()
  const [choice, setChoice] = React.useState<{ item: StoreItem; groups: AddonGroup[] } | null>(null)
  const context = useQuery({ queryKey: posKeys.context, queryFn: posApi.context })
  const items = useQuery({
    queryKey: posKeys.items('', categoryId),
    queryFn: () => posApi.listItems('', categoryId, { page: 0, size: 40 }),
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const session = context.data?.session
  const methods = (context.data?.paymentMethods ?? []).filter(isOfflinePayment)
  const total = cart.reduce((sum, line) => sum + lineAmount(line.price, line.addonUnit, line.quantity), 0)
  const quantity = cart.reduce((sum, line) => sum + line.quantity, 0)
  const wide = useMediaQuery('(min-width: 768px)')

  const commit = (item: StoreItem, groups: AddonGroup[], addonIds: string[]) => {
    const picked = addonSelection(groups, addonIds)
    setCart((current) => {
      const existing = current.find((line) => line.variantId === item.variantId && sameAddonIds(line.addonIds, addonIds))
      if (existing) return current.map((line) => line === existing ? { ...line, quantity: line.quantity + 1 } : line)
      return [...current, {
        key: `${item.variantId}:${crypto.randomUUID()}`,
        variantId: item.variantId,
        displayName: item.displayName,
        quantity: 1,
        price: Number(item.price),
        addonIds,
        addonUnit: picked.unit,
        addonNames: picked.names,
      }]
    })
  }

  /** Produto com complementos abre a escolha; sem complementos entra direto no carrinho. */
  const add = async (item: StoreItem) => {
    try {
      const detail = await queryClient.fetchQuery({
        queryKey: posKeys.item(item.variantId),
        queryFn: () => posApi.item(item.variantId),
        staleTime: 60_000,
      })
      const groups = visibleAddonGroups(detail.addonGroups)
      if (groups.length > 0) {
        setChoice({ item, groups })
        return
      }
      commit(item, [], [])
    } catch (error) {
      toastApiError(error)
    }
  }

  const pay = useMutation({
    mutationFn: () => {
      const method = methods[0]
      if (!method) throw new Error(t('experience.kioskNoCash'))
      return posApi.createSale({
        items: cart.map((line) => ({ variantId: line.variantId, quantity: String(line.quantity), addonIds: line.addonIds })),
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
      {(context.data?.categories.length ?? 0) > 0 ? (
        <CategoryFilter categories={context.data?.categories ?? []} value={categoryId} onChange={setCategoryId} />
      ) : null}
      <div className={`grid flex-1 gap-4 ${wide ? 'grid-cols-[minmax(0,2fr)_minmax(18rem,1fr)]' : ''}`}>
        <div className="grid content-start grid-cols-2 gap-3 md:grid-cols-3">
          {items.isError ? <QueryError error={items.error} onRetry={() => void items.refetch()} /> : null}
          {(items.data?.content ?? []).map((item) => (
            <ProductTile key={item.variantId} item={item} size="kiosk" disabled={!session} onSelect={(picked) => void add(picked)} />
          ))}
        </div>
        {wide ? (
        <aside className="rounded-lg border p-4">
          <h2 className="text-xl font-semibold">{t('pos.cart')}</h2>
          <ul className="mt-3 space-y-2 text-lg">
            {cart.map((line) => (
              <li key={line.key}>
                {line.quantity}× {line.displayName}
                {line.addonNames.length > 0 ? (
                  <span className="block text-sm text-muted-foreground">{line.addonNames.join(', ')}</span>
                ) : null}
              </li>
            ))}
          </ul>
          <p className="mt-4 text-2xl font-bold">{formatMoney(total.toFixed(2))}</p>
          <Button className="mt-4 w-full" size="lg" disabled={!session || !cart.length || pay.isPending} onClick={() => pay.mutate()}>
            {t('experience.kioskPay')}
          </Button>
        </aside>
        ) : null}
      </div>
      <AddonDialog
        choice={choice ? { key: choice.item.variantId, title: choice.item.displayName, groups: choice.groups, initialIds: [] } : null}
        confirmLabel={t('pos.addToCart')}
        onClose={() => setChoice(null)}
        onConfirm={(ids) => {
          if (choice) commit(choice.item, choice.groups, ids)
          setChoice(null)
        }}
      />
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
