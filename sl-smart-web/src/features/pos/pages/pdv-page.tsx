import * as React from 'react'
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Minus, Plus, Star, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input, MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Sheet, SheetBody, SheetContent, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { Skeleton } from '@/components/ui/skeleton'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { formatMoney, maskDecimal, maskDocument, parseDecimal } from '@/lib/format'
import { cn } from '@/lib/utils'
import { CustomerPicker } from '@/features/customers/components/customer-picker'
import type { Customer } from '@/features/customers/api/customers-api'
import { BarcodeScanner } from '@/features/experience/components/barcode-scanner'
import { experienceApi } from '@/features/experience/api/experience-api'
import { isOfflinePayment, offlineApi, offlineKeys } from '@/features/offline/api/offline-api'
import { cacheSnapshot, enqueueSale, listQueuedSales, syncQueuedSales } from '@/features/offline/offline-queue'
import { useSessionStore } from '@/stores/session-store'
import {
  posApi,
  posKeys,
  type AddonGroup,
  type PaymentMethod,
  type Sale,
  type StoreItem,
} from '../api/pos-api'
import { SaleReceiptTicket } from '../components/sale-receipt-ticket'
import { SendToTabDialog } from '../components/send-to-tab-dialog'
import {
  addonGroupCount,
  addonSelection,
  findExact,
  invalidAddonGroup,
  isExactCode,
  lineAmount,
  requiresAddonChoice,
  saleNeedsReceipt,
  sameAddonIds,
  visibleAddonGroups,
} from '../pos-catalog'

const PAGE_SIZE = 40
const FAVORITES = 'FAVORITES'
const CASH_BILLS = [5, 10, 20, 50, 100]

interface CartLine {
  key: string
  variantId: string
  displayName: string
  quantity: number
  unitPrice: number
  notes: string
  notesOpen: boolean
  addonIds: string[]
  addonUnit: number
  addonNames: string[]
  groups: AddonGroup[]
}

interface PayLine {
  key: string
  paymentMethodId: string
  amount: string
  received: string
}

interface AddonDraft {
  item: StoreItem
  groups: AddonGroup[]
  lineKey?: string
  initialIds: string[]
}

type SalePayments = Array<{ paymentMethodId: string; amount: string; receivedAmount?: string }>

function asNumber(value: string | number | null | undefined): number {
  if (value === null || value === undefined || value === '') return 0
  return Number(value)
}

function roundMoney(value: number): number {
  return Math.round(value * 100) / 100
}

function mergeById(primary: StoreItem[], extra: StoreItem[]): StoreItem[] {
  const seen = new Set(primary.map((item) => item.variantId))
  return [...primary, ...extra.filter((item) => !seen.has(item.variantId))]
}

function focusPos(kind: 'discount' | 'document' | 'customer') {
  document.querySelectorAll('details[data-pos="more"]').forEach((node) => node.setAttribute('open', ''))
  document.querySelector<HTMLInputElement>(`input[data-pos="${kind}"]`)?.focus()
}

export function PdvPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can, user } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const storeName = user?.stores.find((store) => store.id === activeStoreId)?.name
    ?? user?.stores[0]?.name
    ?? user?.tenant?.tradeName
    ?? t('common.appName')
  const searchRef = React.useRef<HTMLInputElement>(null)
  const [search, setSearch] = React.useState('')
  const [debouncedSearch, setDebouncedSearch] = React.useState('')
  const [categoryId, setCategoryId] = React.useState<string>()
  const [cart, setCart] = React.useState<CartLine[]>([])
  const [discount, setDiscount] = React.useState('')
  const [surcharge, setSurcharge] = React.useState('')
  const [customerDocument, setCustomerDocument] = React.useState('')
  const [customer, setCustomer] = React.useState<Customer | null>(null)
  const [pin, setPin] = React.useState('')
  const [mobileCart, setMobileCart] = React.useState(false)
  const [payOpen, setPayOpen] = React.useState(false)
  const [payingSale, setPayingSale] = React.useState<Sale | null>(null)
  const [receipt, setReceipt] = React.useState<Sale | null>(null)
  const [receiptOpen, setReceiptOpen] = React.useState(false)
  const [banner, setBanner] = React.useState(false)
  const [scanOpen, setScanOpen] = React.useState(false)
  const [tabOpen, setTabOpen] = React.useState(false)
  const [addonDraft, setAddonDraft] = React.useState<AddonDraft | null>(null)
  const [lastVariantId, setLastVariantId] = React.useState<string>()
  const [pendingCount, setPendingCount] = React.useState(0)
  const [online, setOnline] = React.useState(() => (typeof navigator === 'undefined' ? true : navigator.onLine))
  const [busy, setBusy] = React.useState(false)
  const inFlight = React.useRef(false)
  const intentKey = React.useRef<string | null>(null)
  const keepPaying = React.useRef(false)
  const focusCustomer = React.useRef(false)
  const canManageTabs = can(PERMISSIONS.tabManage)
  const canCancelCompleted = can(PERMISSIONS.pdvCancelItem)
  const favoriteOnly = categoryId === FAVORITES
  const apiCategory = !categoryId || favoriteOnly ? undefined : categoryId

  const context = useQuery({ queryKey: posKeys.context, queryFn: posApi.context })
  const items = useInfiniteQuery({
    queryKey: [...posKeys.items(debouncedSearch, apiCategory), 'pages'],
    queryFn: ({ pageParam }) => posApi.listItems(debouncedSearch, apiCategory, { page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const suspended = useQuery({
    queryKey: posKeys.sales('SUSPENDED'),
    queryFn: () => posApi.listSales('SUSPENDED', { page: 0, size: 10 }),
  })
  const snapshot = useQuery({
    queryKey: offlineKeys.snapshot,
    queryFn: async () => {
      const data = await offlineApi.snapshot()
      await cacheSnapshot(data)
      return data
    },
    retry: false,
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const upsell = useQuery({
    queryKey: ['insights', 'upsell', lastVariantId],
    queryFn: () => experienceApi.upsell(lastVariantId!),
    enabled: Boolean(lastVariantId),
    retry: false,
  })

  React.useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search), 200)
    return () => window.clearTimeout(timer)
  }, [search])

  React.useEffect(() => {
    searchRef.current?.focus()
  }, [])

  const refreshQueue = React.useCallback(() => {
    void listQueuedSales().then((queued) => setPendingCount(queued.length))
  }, [])

  React.useEffect(() => {
    refreshQueue()
    function onStatus() {
      setOnline(navigator.onLine)
      if (navigator.onLine) {
        void syncQueuedSales().then((result) => {
          refreshQueue()
          if (result.synced) toast.success(t('offline.synced', { count: result.synced }))
          if (result.failed) toast.error(t('offline.syncFailed', { count: result.failed }))
        })
      }
    }
    window.addEventListener('online', onStatus)
    window.addEventListener('offline', onStatus)
    return () => {
      window.removeEventListener('online', onStatus)
      window.removeEventListener('offline', onStatus)
    }
  }, [refreshQueue, t])

  const session = context.data?.session
  const methods = React.useMemo(
    () => context.data?.paymentMethods.filter((method) => method.active) ?? [],
    [context.data?.paymentMethods],
  )
  const favorites = React.useMemo(
    () => new Set(context.data?.favoriteVariantIds ?? []),
    [context.data?.favoriteVariantIds],
  )
  const grid = React.useMemo(() => {
    if (items.data) return items.data.pages.flatMap((page) => page.content)
    if (items.isError) return snapshot.data?.items ?? []
    return []
  }, [items.data, items.isError, snapshot.data?.items])
  const pool = React.useMemo(
    () => mergeById(grid, snapshot.data?.items ?? []),
    [grid, snapshot.data?.items],
  )
  const sellable = !online || items.isError || items.hasNextPage ? pool : grid
  const visible = favoriteOnly ? sellable.filter((item) => favorites.has(item.variantId)) : grid
  const poolRef = React.useRef(pool)

  const subtotal = cart.reduce((sum, line) => sum + lineAmount(line.unitPrice, line.addonUnit, line.quantity), 0)
  const discountValue = Number(parseDecimal(discount) ?? 0)
  const surchargeValue = Number(parseDecimal(surcharge) ?? 0)
  const total = Math.max(0, roundMoney(subtotal - discountValue + surchargeValue))
  const payTotal = payingSale ? asNumber(payingSale.total) : total
  const payable = cart.some((line) => line.quantity > 0)

  const salePayload = React.useCallback((payments?: SalePayments) => ({
    items: cart.filter((line) => line.quantity > 0).map((line) => ({
      variantId: line.variantId,
      quantity: String(line.quantity),
      notes: line.notes || undefined,
      addonIds: line.addonIds,
    })),
    discountAmount: discountValue ? discountValue.toFixed(2) : undefined,
    surchargeAmount: surchargeValue ? surchargeValue.toFixed(2) : undefined,
    customerId: customer?.id,
    customerDocument: customerDocument || customer?.document || undefined,
    pin: pin || undefined,
    payments,
  }), [cart, customer, customerDocument, discountValue, pin, surchargeValue])

  const saleSignature = JSON.stringify(salePayload())

  const commitLine = React.useCallback((item: StoreItem, groups: AddonGroup[], addonIds: string[]) => {
    const picked = addonSelection(groups, addonIds)
    setCart((current) => {
      const existing = current.find((line) => line.variantId === item.variantId && sameAddonIds(line.addonIds, addonIds))
      if (existing) {
        return current.map((line) => (
          line.key === existing.key ? { ...line, quantity: line.quantity + 1 } : line
        ))
      }
      return [
        ...current,
        {
          key: crypto.randomUUID(),
          variantId: item.variantId,
          displayName: item.displayName,
          quantity: 1,
          unitPrice: asNumber(item.price),
          notes: '',
          notesOpen: false,
          addonIds,
          addonUnit: picked.unit,
          addonNames: picked.names,
          groups,
        },
      ]
    })
    setLastVariantId(item.variantId)
  }, [])

  const addProduct = React.useCallback(async (item: StoreItem, focusSearch = false) => {
    if (!session) return
    let groups: AddonGroup[] = []
    try {
      const detail = await queryClient.fetchQuery({
        queryKey: posKeys.item(item.variantId),
        queryFn: () => posApi.item(item.variantId),
        staleTime: 60_000,
      })
      groups = visibleAddonGroups(detail.addonGroups)
    } catch (error) {
      if (navigator.onLine) {
        toastApiError(error)
        return
      }
    }
    if (requiresAddonChoice(groups)) {
      setAddonDraft({ item, groups, initialIds: [] })
      return
    }
    commitLine(item, groups, [])
    if (focusSearch) searchRef.current?.focus()
  }, [commitLine, queryClient, session])

  const addProductRef = React.useRef(addProduct)

  const onScanned = React.useCallback((code: string) => {
    setScanOpen(false)
    void (async () => {
      const local = findExact(poolRef.current, code)
      if (local) {
        await addProductRef.current(local, true)
        return
      }
      try {
        const result = await posApi.listItems(code, undefined, { page: 0, size: PAGE_SIZE })
        const matches = result.content.filter((item) => isExactCode(item, code))
        const match = matches[0]
        if (matches.length === 1 && match) await addProductRef.current(match, true)
        else toast.error(t('pos.noItems'))
      } catch (error) {
        toastApiError(error)
      }
    })()
  }, [t])

  const addExactCode = React.useCallback(async (term: string) => {
    const local = findExact(poolRef.current, term)
    if (local) {
      setSearch('')
      await addProductRef.current(local, true)
      return
    }
    try {
      const result = await posApi.listItems(term, undefined, { page: 0, size: PAGE_SIZE })
      const matches = result.content.filter((item) => isExactCode(item, term))
      const match = matches[0]
      if (matches.length === 1 && match) {
        setSearch('')
        await addProductRef.current(match, true)
      }
    } catch (error) {
      toastApiError(error)
    }
  }, [])

  const openPay = React.useCallback((sale?: Sale) => {
    setPayingSale(sale ?? null)
    setPayOpen(true)
  }, [])

  const requestCustomer = React.useCallback(() => {
    keepPaying.current = true
    focusCustomer.current = true
    setPayOpen(false)
    toast.error(t('pos.customerForCredit'))
  }, [t])

  React.useEffect(() => {
    if (payOpen) return
    if (keepPaying.current) keepPaying.current = false
    if (focusCustomer.current) {
      focusCustomer.current = false
      focusPos('customer')
    }
  }, [payOpen])

  const release = React.useCallback(() => {
    inFlight.current = false
    setBusy(false)
  }, [])

  const presentSale = React.useCallback((sale: Sale) => {
    setReceipt(sale)
    if (saleNeedsReceipt(sale)) {
      setReceiptOpen(true)
      setBanner(false)
      return
    }
    setReceiptOpen(false)
    setBanner(true)
    searchRef.current?.focus()
  }, [])

  const clearDraft = React.useCallback(() => {
    setCart([])
    setDiscount('')
    setSurcharge('')
    setCustomerDocument('')
    setCustomer(null)
    setPin('')
    setPayOpen(false)
    setPayingSale(null)
    setMobileCart(false)
    intentKey.current = null
  }, [])

  const afterSale = React.useCallback(async (sale: Sale) => {
    await queryClient.invalidateQueries({ queryKey: posKeys.context })
    await queryClient.invalidateQueries({ queryKey: posKeys.sales() })
    clearDraft()
    presentSale(sale)
    toast.success(sale.status === 'SUSPENDED' ? t('pos.suspendedOk') : sale.status === 'AWAITING_PAYMENT' ? t('pos.awaitingPix') : t('pos.completed'))
  }, [clearDraft, presentSale, queryClient, t])

  const createSale = useMutation({
    mutationFn: (payload: { body: Record<string, unknown>; key: string }) => posApi.createSale(payload.body, payload.key),
    onSuccess: (sale) => {
      intentKey.current = null
      void afterSale(sale).finally(release)
    },
    onError: (error) => {
      release()
      toastApiError(error)
    },
  })

  const paySale = useMutation({
    mutationFn: ({ id, body, key }: { id: string; body: { payments: SalePayments }; key: string }) =>
      posApi.paySale(id, body, key),
    onSuccess: (sale) => {
      intentKey.current = null
      void afterSale(sale).finally(release)
    },
    onError: (error) => {
      release()
      toastApiError(error)
    },
  })

  const checkout = React.useCallback((payments: SalePayments): boolean => {
    const needsCustomer = payments.some((line) => methods.find((method) => method.id === line.paymentMethodId)?.kind === 'STORE_CREDIT')
    if (needsCustomer && !customer) {
      requestCustomer()
      return false
    }
    if (!navigator.onLine) {
      const allowed = payments.every((line) => {
        const method = methods.find((item) => item.id === line.paymentMethodId)
        return method ? isOfflinePayment(method) : false
      })
      if (!allowed) {
        toast.error(t('offline.onlyCashLike'))
        return false
      }
    }
    if (inFlight.current) return false
    inFlight.current = true
    setBusy(true)
    const key = intentKey.current ?? crypto.randomUUID()
    intentKey.current = key
    const body = salePayload(payments)
    if (payingSale) {
      paySale.mutate({ id: payingSale.id, body: { payments }, key })
      return true
    }
    if (!navigator.onLine) {
      void enqueueSale({ ...body, payments }, key)
        .then(() => {
          refreshQueue()
          clearDraft()
          intentKey.current = null
          toast.message(t('offline.queued'))
        })
        .catch((error: unknown) => toastApiError(error))
        .finally(release)
      return true
    }
    createSale.mutate({ body, key })
    return true
  }, [clearDraft, createSale, customer, methods, paySale, payingSale, refreshQueue, release, requestCustomer, salePayload, t])

  const confirmPix = useMutation({
    mutationFn: (paymentId: string) => posApi.confirmPayment(paymentId),
    onSuccess: (sale) => {
      presentSale(sale)
      toast.success(t('pos.pixConfirmed'))
    },
    onError: (error) => toastApiError(error),
  })

  const cancelSale = useMutation({
    mutationFn: ({ id, reason, operationPin }: { id: string; reason: string; operationPin?: string }) =>
      posApi.cancelSale(id, reason, operationPin),
    onSuccess: async (sale) => {
      setReceipt(sale)
      setReceiptOpen(true)
      setBanner(false)
      await queryClient.invalidateQueries({ queryKey: posKeys.context })
      await queryClient.invalidateQueries({ queryKey: posKeys.sales() })
      toast.success(t('pos.cancelled'))
    },
    onError: (error) => toastApiError(error),
  })

  const toggleFavorite = useMutation({
    mutationFn: (variantId: string) => favorites.has(variantId) ? posApi.removeFavorite(variantId) : posApi.addFavorite(variantId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: posKeys.context })
    },
    onError: (error) => toastApiError(error),
  })

  React.useEffect(() => {
    poolRef.current = sellable
  }, [sellable])

  React.useEffect(() => {
    addProductRef.current = addProduct
  }, [addProduct])

  React.useEffect(() => {
    if (!inFlight.current) intentKey.current = null
  }, [saleSignature])

  React.useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key === 'F2') {
        event.preventDefault()
        searchRef.current?.focus()
      } else if (event.key === 'F4') {
        event.preventDefault()
        focusPos('discount')
      } else if (event.key === 'F6') {
        event.preventDefault()
        focusPos('document')
      } else if (event.key === 'F8') {
        event.preventDefault()
        if (inFlight.current) return
        if ((cart.length && session) || payingSale) openPay(payingSale ?? undefined)
      } else if (event.key === 'F10') {
        event.preventDefault()
        if (inFlight.current) return
        if (payOpen) {
          window.document.getElementById('pos-pay-form')?.dispatchEvent(new Event('submit', { cancelable: true, bubbles: true }))
        } else if ((cart.length && session) || payingSale) {
          openPay(payingSale ?? undefined)
        }
      } else if (event.key === 'Escape') {
        setPayOpen(false)
        setTabOpen(false)
        setMobileCart(false)
        setAddonDraft(null)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [cart.length, session, payOpen, payingSale, openPay])

  const pending = busy || createSale.isPending || paySale.isPending
  const maxDiscount = context.data?.operator.maxDiscountPercent

  const confirmAddons = (ids: string[]) => {
    if (!addonDraft) return
    const picked = addonSelection(addonDraft.groups, ids)
    if (addonDraft.lineKey) {
      setCart((current) => current.map((line) => (
        line.key === addonDraft.lineKey
          ? { ...line, addonIds: ids, addonUnit: picked.unit, addonNames: picked.names, groups: addonDraft.groups }
          : line
      )))
    } else {
      commitLine(addonDraft.item, addonDraft.groups, ids)
    }
    setAddonDraft(null)
  }

  const dismissReceipt = () => {
    setReceipt(null)
    setReceiptOpen(false)
    setBanner(false)
    searchRef.current?.focus()
  }

  if (context.isError) return <QueryError error={context.error} onRetry={() => void context.refetch()} />

  const cartPanel = (idPrefix: string) => (
    <CartPanel
      idPrefix={idPrefix}
      cart={cart}
      setCart={setCart}
      discount={discount}
      setDiscount={setDiscount}
      surcharge={surcharge}
      setSurcharge={setSurcharge}
      document={customerDocument}
      setDocument={setCustomerDocument}
      customer={customer}
      setCustomer={setCustomer}
      pin={pin}
      setPin={setPin}
      hasPin={context.data?.operator.hasOperationPin ?? false}
      maxDiscount={maxDiscount}
      subtotal={subtotal}
      total={total}
      disabled={!session}
      onPay={() => openPay(payingSale ?? undefined)}
      onSuspend={() => {
        if (inFlight.current) return
        inFlight.current = true
        setBusy(true)
        const key = intentKey.current ?? crypto.randomUUID()
        intentKey.current = key
        createSale.mutate({ body: salePayload(), key })
      }}
      onEditAddons={(line) => setAddonDraft({
        item: {
          variantId: line.variantId,
          productId: '',
          productName: line.displayName,
          displayName: line.displayName,
          barcodes: [],
          type: '',
          unit: '',
          ageRestricted: false,
          sendToKitchen: false,
          price: String(line.unitPrice),
        },
        groups: line.groups,
        lineKey: line.key,
        initialIds: line.addonIds,
      })}
      onSendToTab={canManageTabs ? () => setTabOpen(true) : undefined}
      pending={pending}
      payable={payable}
    />
  )

  return (
    <div className="flex h-[calc(100dvh-5.5rem)] min-h-0 gap-3 overflow-hidden lg:h-[calc(100dvh-6rem)]">
      <section className="flex min-h-0 min-w-0 flex-1 flex-col gap-3 overflow-hidden">
        <div className="flex shrink-0 flex-col gap-2 sm:flex-row">
          <Input
            ref={searchRef}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            onKeyDown={(event) => {
              if (event.key !== 'Enter') return
              event.preventDefault()
              const term = event.currentTarget.value.trim()
              if (term) void addExactCode(term)
            }}
            placeholder={t('pos.searchPlaceholder')}
            aria-label={t('common.search')}
            autoComplete="off"
          />
          <Button type="button" variant="outline" onClick={() => setScanOpen(true)}>
            {t('pos.scan')}
          </Button>
          <Button variant="outline" asChild>
            <Link to="/quiosque">{t('nav.kiosk')}</Link>
          </Button>
          {!session && (
            <Button asChild>
              <Link to="/caixa">{t('pos.openCash')}</Link>
            </Button>
          )}
        </div>
        {!online ? <Alert variant="warning">{t('offline.banner')}</Alert> : null}
        {pendingCount > 0 ? <p className="text-sm text-muted-foreground">{t('offline.pending', { count: pendingCount })}</p> : null}
        {!session ? <Alert variant="warning">{t('pos.noSession')}</Alert> : null}
        {banner && receipt ? (
          <div role="status" className="flex flex-wrap items-center gap-2 rounded-lg border bg-card p-3">
            <p className="text-lg font-semibold tabular-nums">{t('pos.saleReady', { number: receipt.number, total: formatMoney(receipt.total) })}</p>
            <Button type="button" variant="outline" onClick={() => window.print()}>{t('pos.print')}</Button>
            {receipt.status !== 'CANCELLED' && (receipt.status === 'SUSPENDED' || canCancelCompleted) ? (
              <Button type="button" variant="outline" onClick={() => setReceiptOpen(true)}>{t('pos.cancelSale')}</Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={dismissReceipt}>{t('common.close')}</Button>
          </div>
        ) : null}
        <SegmentedControl
          scroll
          label={t('pos.categories')}
          value={categoryId ?? 'ALL'}
          onValueChange={(value) => setCategoryId(value === 'ALL' ? undefined : value)}
          size="touch"
          options={[
            { value: 'ALL', label: t('pos.allCategories') },
            { value: FAVORITES, label: t('pos.favorites') },
            ...(context.data?.categories ?? []).map((category) => ({ value: category.id, label: category.name })),
          ]}
        />
        {(upsell.data ?? []).length > 0 ? (
          <div className="flex flex-wrap gap-2" aria-label={t('experience.assistantTitle')}>
            {(upsell.data ?? []).map((item) => (
              <Button key={item.variantId} type="button" size="lg" variant="secondary" disabled={!session} onClick={() => {
                const found = sellable.find((row) => row.variantId === item.variantId)
                if (found) void addProduct(found)
              }}>
                {item.displayName}
              </Button>
            ))}
          </div>
        ) : null}
        <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain pb-24 md:pb-1">
        {items.isPending ? (
          <div className="grid grid-cols-[repeat(auto-fill,minmax(9.25rem,1fr))] gap-2" aria-busy="true" aria-label={t('common.loading')}>
            {Array.from({ length: 8 }, (_, index) => (
              <Skeleton key={index} className="h-24" />
            ))}
          </div>
        ) : null}
        {items.isError && !snapshot.data ? (
          <QueryError error={items.error} onRetry={() => void items.refetch()} />
        ) : null}
        {!items.isPending && !(items.isError && !snapshot.data) ? (
          <div className="grid grid-cols-[repeat(auto-fill,minmax(9.25rem,1fr))] gap-2">
            {visible.map((item) => (
              <div key={item.variantId} className="flex min-w-0 items-start gap-1">
                <button
                  type="button"
                  disabled={!session}
                  onClick={() => void addProduct(item)}
                  className="flex min-h-24 min-w-0 flex-1 flex-col gap-1 overflow-hidden rounded-lg border bg-card p-3 text-left hover:border-primary disabled:opacity-50"
                >
                  {item.thumbnailUrl ? (
                    <img src={item.thumbnailUrl} alt="" className="mb-1 h-16 w-full rounded-lg object-cover" />
                  ) : null}
                  <span className="line-clamp-2 text-sm font-medium">{item.displayName}</span>
                  <span className="text-lg font-semibold tabular-nums">{formatMoney(item.price)}</span>
                </button>
                <Button
                  type="button"
                  size="icon"
                  variant="ghost"
                  className="size-11 shrink-0"
                  aria-label={t('pos.favorite')}
                  aria-pressed={favorites.has(item.variantId)}
                  onClick={() => toggleFavorite.mutate(item.variantId)}
                >
                  <Star className={favorites.has(item.variantId) ? 'fill-brand-indicator text-brand-indicator' : ''} />
                </Button>
              </div>
            ))}
          </div>
        ) : null}
        {!items.isPending && visible.length === 0 && !(items.isError && !snapshot.data) ? (
          <p className="text-sm text-muted-foreground">{favoriteOnly ? t('pos.noFavorites') : t('pos.noItems')}</p>
        ) : null}
        {items.hasNextPage && !favoriteOnly ? (
          <Button type="button" variant="outline" disabled={items.isFetchingNextPage} onClick={() => void items.fetchNextPage()}>
            {items.isFetchingNextPage ? t('common.loading') : t('pos.loadMore')}
          </Button>
        ) : null}
        {(suspended.data?.content.length ?? 0) > 0 && (
          <div className="rounded-lg border p-3">
            <p className="mb-2 text-sm font-medium">{t('pos.suspended')}</p>
            <ul className="grid gap-1 text-sm">
              {suspended.data?.content.map((sale) => (
                <li key={sale.id} className="flex items-center justify-between gap-2">
                  <span>{sale.number}</span>
                  <span className="tabular-nums">{formatMoney(sale.total)}</span>
                  <Button type="button" size="lg" variant="outline" disabled={!session} onClick={() => openPay(sale)}>
                    {t('pos.resume')}
                  </Button>
                </li>
              ))}
            </ul>
          </div>
        )}
        <p className="mt-3 hidden text-xs text-muted-foreground pointer-fine:block">{t('pos.shortcuts')}</p>
        </div>
      </section>
      <aside className="hidden h-full w-80 shrink-0 md:block xl:w-96">{cartPanel('pos')}</aside>
      <div className="md:hidden">
        {!mobileCart ? (
          <div className="fixed inset-x-0 bottom-0 z-30 flex items-center gap-3 border-t bg-card p-3 shadow-overlay">
            <button type="button" className="min-w-0 flex-1 text-left" onClick={() => setMobileCart(true)}>
              <span className="block text-sm text-muted-foreground">{t('pos.cart')} ({cart.length})</span>
              <span className="block text-2xl font-semibold tabular-nums">{formatMoney(total)}</span>
            </button>
            <Button type="button" size="touch" disabled={!session || !payable || pending} onClick={() => openPay(payingSale ?? undefined)}>
              {t('pos.pay')}
            </Button>
          </div>
        ) : null}
        <Sheet open={mobileCart} onOpenChange={setMobileCart}>
          <SheetContent side="bottom" className="max-h-[90dvh]">
            <SheetHeader>
              <SheetTitle>{t('pos.cart')}</SheetTitle>
            </SheetHeader>
            <SheetBody className="flex min-h-0 flex-col overflow-hidden">
              <div className="flex h-[min(72dvh,100%)] min-h-0 flex-col">{cartPanel('pos-mobile')}</div>
            </SheetBody>
          </SheetContent>
        </Sheet>
      </div>
      <PaymentDialog
        open={payOpen}
        onOpenChange={(open) => {
          setPayOpen(open)
          if (!open && !keepPaying.current) setPayingSale(null)
          keepPaying.current = false
        }}
        methods={methods}
        total={payTotal}
        pending={pending}
        hasCustomer={Boolean(customer)}
        onNeedCustomer={requestCustomer}
        onConfirm={checkout}
      />
      <SendToTabDialog
        open={tabOpen}
        onOpenChange={setTabOpen}
        lines={cart.filter((line) => line.quantity > 0).map((line) => ({
          variantId: line.variantId,
          quantity: line.quantity,
          notes: line.notes,
          addonIds: line.addonIds,
        }))}
        onDone={() => {
          clearDraft()
        }}
      />
      <AddonDialog draft={addonDraft} onClose={() => setAddonDraft(null)} onConfirm={confirmAddons} />
      <Dialog open={scanOpen} onOpenChange={setScanOpen}>
        <DialogContent sheetOnCompact aria-describedby={undefined}>
          <DialogHeader>
            <DialogTitle>{t('pos.scan')}</DialogTitle>
          </DialogHeader>
          {scanOpen ? <BarcodeScanner onDetected={onScanned} onClose={() => setScanOpen(false)} /> : null}
        </DialogContent>
      </Dialog>
      <ReceiptDialog
        open={receiptOpen}
        sale={receipt}
        hasPin={context.data?.operator.hasOperationPin ?? false}
        onClose={dismissReceipt}
        onConfirmPix={(id) => confirmPix.mutate(id)}
        confirming={confirmPix.isPending}
        canCancel={Boolean(receipt && receipt.status !== 'CANCELLED' && (receipt.status === 'SUSPENDED' || canCancelCompleted))}
        onCancel={(reason, operationPin) => receipt && cancelSale.mutate({ id: receipt.id, reason, operationPin })}
        cancelling={cancelSale.isPending}
      />
      {receipt ? <SaleReceiptTicket sale={receipt} storeName={storeName} /> : null}
    </div>
  )
}

function CartPanel({
  idPrefix, cart, setCart, discount, setDiscount, surcharge, setSurcharge, document, setDocument, customer, setCustomer,
  pin, setPin, hasPin, maxDiscount, subtotal, total, disabled, onPay, onSuspend, onEditAddons, onSendToTab, pending, payable,
}: {
  idPrefix: string
  cart: CartLine[]
  setCart: React.Dispatch<React.SetStateAction<CartLine[]>>
  discount: string
  setDiscount: (value: string) => void
  surcharge: string
  setSurcharge: (value: string) => void
  document: string
  setDocument: (value: string) => void
  customer: Customer | null
  setCustomer: (value: Customer | null) => void
  pin: string
  setPin: (value: string) => void
  hasPin: boolean
  maxDiscount?: string | number | null
  subtotal: number
  total: number
  disabled: boolean
  onPay: () => void
  onSuspend: () => void
  onEditAddons: (line: CartLine) => void
  onSendToTab?: () => void
  pending: boolean
  payable: boolean
}) {
  const { t } = useTranslation()
  return (
    <div className="flex h-full min-h-0 flex-col gap-3 overflow-hidden rounded-lg border bg-card p-4">
      <h2 className="shrink-0 text-lg font-semibold">{t('pos.cart')}</h2>
      <div className="min-h-0 flex-1 overflow-y-auto">
      {cart.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('pos.emptyCart')}</p>
      ) : (
        <ul className="flex flex-col gap-2">
          {cart.map((line) => (
            <li key={line.key} className="rounded-lg border p-2">
              <div className="flex items-start justify-between gap-2">
                <p className="text-sm font-medium">{line.displayName}</p>
                <Button type="button" size="icon" variant="ghost" className="size-11" aria-label={t('common.remove')} onClick={() => setCart((current) => current.filter((item) => item.key !== line.key))}>
                  <Trash2 />
                </Button>
              </div>
              {line.addonNames.length > 0 ? (
                <p className="text-xs text-muted-foreground">{line.addonNames.join(', ')}</p>
              ) : null}
              <div className="mt-2 flex flex-wrap items-center gap-2">
                <Button
                  type="button"
                  size="icon"
                  variant="outline"
                  className="size-11"
                  aria-label={t('pos.decrease')}
                  onClick={() => setCart((current) => (
                    line.quantity <= 1
                      ? current.filter((item) => item.key !== line.key)
                      : current.map((item) => item.key === line.key ? { ...item, quantity: item.quantity - 1 } : item)
                  ))}
                >
                  <Minus />
                </Button>
                <Input
                  className="h-11 w-16 text-center tabular-nums"
                  inputMode="numeric"
                  aria-label={t('pos.quantity')}
                  value={line.quantity === 0 ? '' : String(line.quantity)}
                  onChange={(event) => {
                    const digits = event.target.value.replace(/\D/g, '').slice(0, 6)
                    const quantity = digits === '' ? 0 : Number(digits)
                    setCart((current) => current.map((item) => item.key === line.key ? { ...item, quantity } : item))
                  }}
                  onBlur={(event) => {
                    const quantity = Number(event.currentTarget.value)
                    if (!Number.isFinite(quantity) || quantity < 1) {
                      setCart((current) => current.filter((item) => item.key !== line.key))
                    }
                  }}
                />
                <Button
                  type="button"
                  size="icon"
                  variant="outline"
                  className="size-11"
                  aria-label={t('pos.increase')}
                  onClick={() => setCart((current) => current.map((item) => item.key === line.key ? { ...item, quantity: Math.max(1, item.quantity) + 1 } : item))}
                >
                  <Plus />
                </Button>
                <span className="ml-auto text-sm font-semibold tabular-nums">{formatMoney(lineAmount(line.unitPrice, line.addonUnit, line.quantity))}</span>
              </div>
              {line.notesOpen ? (
                <Input
                  className="mt-2 h-11"
                  value={line.notes}
                  onChange={(event) => setCart((current) => current.map((item) => item.key === line.key ? { ...item, notes: event.target.value } : item))}
                  placeholder={t('pos.notes')}
                  aria-label={t('pos.notes')}
                />
              ) : (
                <Button
                  type="button"
                  variant="ghost"
                  className="mt-1 h-11 w-full justify-start px-2"
                  onClick={() => setCart((current) => current.map((item) => item.key === line.key ? { ...item, notesOpen: true } : item))}
                >
                  <span className="truncate">{line.notes || t('pos.notes')}</span>
                </Button>
              )}
              {line.groups.length > 0 ? (
                <Button type="button" variant="outline" className="mt-2 h-11" onClick={() => onEditAddons(line)}>
                  {t('pos.editAddons')}
                </Button>
              ) : null}
            </li>
          ))}
        </ul>
      )}
      <details className="mt-3 rounded-lg border px-3 py-2" data-pos="more">
        <summary className="cursor-pointer text-sm font-medium">{t('pos.moreOptions')}</summary>
        <div className="mt-3 grid grid-cols-2 gap-2">
          <div className="grid gap-2">
            <Label htmlFor={`${idPrefix}-discount`}>{t('pos.discount')}</Label>
            <MoneyInput
              id={`${idPrefix}-discount`}
              data-pos="discount"
              value={maskDecimal(discount, 2)}
              onChange={(event) => setDiscount(maskDecimal(event.target.value, 2))}
            />
            {maxDiscount != null && maxDiscount !== '' ? (
              <p className="text-xs text-muted-foreground">{t('pos.discountLimit', { percent: String(maxDiscount).replace(/\.00$/, '') })}</p>
            ) : null}
          </div>
          <div className="grid gap-2">
            <Label htmlFor={`${idPrefix}-surcharge`}>{t('pos.surcharge')}</Label>
            <MoneyInput
              id={`${idPrefix}-surcharge`}
              value={maskDecimal(surcharge, 2)}
              onChange={(event) => setSurcharge(maskDecimal(event.target.value, 2))}
            />
          </div>
          <div className="col-span-2">
            <CustomerPicker
              id={`${idPrefix}-customer`}
              value={customer}
              inputProps={{ 'data-pos': 'customer' }}
              onChange={(next) => {
                setCustomer(next)
                if (next?.document) setDocument(next.document)
              }}
            />
          </div>
          <div className="col-span-2 grid gap-2">
            <Label htmlFor={`${idPrefix}-doc`}>{t('pos.document')}</Label>
            <Input
              id={`${idPrefix}-doc`}
              data-pos="document"
              value={maskDocument(document)}
              onChange={(event) => setDocument(maskDocument(event.target.value))}
            />
          </div>
          {hasPin ? (
            <div className="col-span-2 grid gap-2">
              <Label htmlFor={`${idPrefix}-pin`}>{t('pos.pin')}</Label>
              <Input id={`${idPrefix}-pin`} value={pin} onChange={(event) => setPin(event.target.value)} inputMode="numeric" autoComplete="off" />
            </div>
          ) : null}
        </div>
      </details>
      </div>
      <div className="shrink-0 rounded-lg bg-muted/50 p-3">
        <div className="flex justify-between text-sm">
          <span>{t('pos.subtotal')}</span>
          <span className="tabular-nums">{formatMoney(subtotal)}</span>
        </div>
        <div className="mt-1 flex items-baseline justify-between">
          <span className="text-lg font-semibold">{t('pos.total')}</span>
          <span className="text-3xl font-semibold tabular-nums">{formatMoney(total)}</span>
        </div>
      </div>
      <div className="grid shrink-0 gap-2">
        <Button size="touch" disabled={disabled || !payable || pending} onClick={onPay}>{t('pos.pay')}</Button>
        {onSendToTab ? (
          <Button type="button" size="lg" variant="secondary" disabled={!payable || pending} onClick={onSendToTab}>
            {t('pos.sendToTab')}
          </Button>
        ) : null}
        <Button type="button" size="lg" variant="outline" disabled={disabled || !payable || pending} onClick={onSuspend}>{t('pos.suspend')}</Button>
      </div>
    </div>
  )
}

function AddonDialog({
  draft, onClose, onConfirm,
}: {
  draft: AddonDraft | null
  onClose: () => void
  onConfirm: (ids: string[]) => void
}) {
  return (
    <Dialog open={Boolean(draft)} onOpenChange={(open) => { if (!open) onClose() }}>
      <DialogContent sheetOnCompact className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        {draft ? (
          <AddonForm key={`${draft.lineKey ?? draft.item.variantId}:${draft.initialIds.join(',')}`} draft={draft} onClose={onClose} onConfirm={onConfirm} />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function AddonForm({
  draft, onClose, onConfirm,
}: {
  draft: AddonDraft
  onClose: () => void
  onConfirm: (ids: string[]) => void
}) {
  const { t } = useTranslation()
  const [ids, setIds] = React.useState(draft.initialIds)
  const invalid = invalidAddonGroup(draft.groups, ids)
  const toggle = (group: AddonGroup, optionId: string, checked: boolean) => {
    setIds((current) => {
      if (!checked) return current.filter((id) => id !== optionId)
      const count = addonGroupCount(group, current)
      if (count >= group.maxSelect) return current
      return [...current, optionId]
    })
  }
  return (
    <>
      <DialogHeader>
        <DialogTitle>{draft.item.displayName}</DialogTitle>
        <DialogDescription>{t('pos.addonsHint')}</DialogDescription>
      </DialogHeader>
      <div className="grid gap-4">
        {draft.groups.map((group) => (
          <fieldset key={group.id} className="grid gap-2">
            <legend className="text-sm font-medium">{group.name}</legend>
            <p className="text-xs text-muted-foreground">{t('pos.addonRange', { name: group.name, min: group.minSelect, max: group.maxSelect })}</p>
            {group.options.map((option) => (
              <label key={option.id} className="flex min-h-11 items-center gap-3 text-sm">
                <Checkbox
                  checked={ids.includes(option.id)}
                  onCheckedChange={(checked) => toggle(group, option.id, checked === true)}
                />
                <span>{option.name} · {formatMoney(option.price)}</span>
              </label>
            ))}
          </fieldset>
        ))}
        {invalid ? (
          <p className="text-sm text-destructive" role="alert">
            {t('pos.addonRange', { name: invalid.name, min: invalid.minSelect, max: invalid.maxSelect })}
          </p>
        ) : null}
      </div>
      <DialogFooter>
        <Button type="button" variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="button" disabled={Boolean(invalid)} onClick={() => onConfirm(ids)}>
          {draft.lineKey ? t('common.save') : t('pos.addToCart')}
        </Button>
      </DialogFooter>
    </>
  )
}

function PaymentDialog({
  open, onOpenChange, methods, total, pending, hasCustomer, onNeedCustomer, onConfirm,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  methods: PaymentMethod[]
  total: number
  pending: boolean
  hasCustomer: boolean
  onNeedCustomer: () => void
  onConfirm: (payments: SalePayments) => boolean
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent sheetOnCompact className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        {open ? (
          <PaymentForm
            methods={methods}
            total={total}
            pending={pending}
            hasCustomer={hasCustomer}
            onNeedCustomer={onNeedCustomer}
            onConfirm={onConfirm}
            onClose={() => onOpenChange(false)}
          />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function PaymentForm({
  methods, total, pending, hasCustomer, onNeedCustomer, onConfirm, onClose,
}: {
  methods: PaymentMethod[]
  total: number
  pending: boolean
  hasCustomer: boolean
  onNeedCustomer: () => void
  onConfirm: (payments: SalePayments) => boolean
  onClose: () => void
}) {
  const { t } = useTranslation()
  const gate = React.useRef(false)
  const cash = methods.find((method) => method.kind === 'CASH')
  const first = cash ?? methods[0]
  const [lines, setLines] = React.useState<PayLine[]>([{
    key: crypto.randomUUID(),
    paymentMethodId: first?.id ?? '',
    amount: total.toFixed(2),
    received: total.toFixed(2),
  }])

  React.useEffect(() => {
    if (!pending) gate.current = false
  }, [pending])

  const allocated = roundMoney(lines.reduce((sum, line) => sum + Number(parseDecimal(line.amount) ?? 0), 0))
  const remaining = roundMoney(total - allocated)
  const cashChange = lines.reduce((sum, line) => {
    const method = methods.find((item) => item.id === line.paymentMethodId)
    if (method?.kind !== 'CASH') return sum
    const received = Number(parseDecimal(line.received) ?? 0)
    const amount = Number(parseDecimal(line.amount) ?? 0)
    return sum + Math.max(0, received - amount)
  }, 0)

  const chooseMethod = (lineKey: string, method: PaymentMethod) => {
    if (method.kind === 'STORE_CREDIT' && !hasCustomer) {
      onNeedCustomer()
      return
    }
    setLines((current) => current.map((item) => item.key === lineKey ? { ...item, paymentMethodId: method.id } : item))
  }

  const submit = (event: React.FormEvent) => {
    event.preventDefault()
    if (gate.current || remaining !== 0 || pending || total <= 0) return
    gate.current = true
    const accepted = onConfirm(lines.map((line) => {
      const method = methods.find((item) => item.id === line.paymentMethodId)
      return {
        paymentMethodId: line.paymentMethodId,
        amount: (parseDecimal(line.amount) ?? '0'),
        receivedAmount: method?.kind === 'CASH' ? (parseDecimal(line.received) ?? parseDecimal(line.amount) ?? undefined) : undefined,
      }
    }))
    if (!accepted) gate.current = false
  }

  return (
    <form id="pos-pay-form" className="grid gap-4" onSubmit={submit}>
      <DialogHeader>
        <DialogTitle>{t('pos.paymentTitle')}</DialogTitle>
        <DialogDescription>{t('pos.paymentDescription')}</DialogDescription>
      </DialogHeader>
      <p className="text-3xl font-semibold tabular-nums">{t('pos.total')}: {formatMoney(total)}</p>
      <div className="grid gap-3">
        {lines.map((line, index) => {
          const selected = methods.find((method) => method.id === line.paymentMethodId)
          return (
            <div key={line.key} className="grid gap-2 rounded-lg border p-3">
              <div className="flex flex-wrap gap-2">
                {methods.map((method) => (
                  <Button
                    key={method.id}
                    type="button"
                    size="lg"
                    variant={line.paymentMethodId === method.id ? 'default' : 'outline'}
                    onClick={() => chooseMethod(line.key, method)}
                  >
                    {method.name}
                  </Button>
                ))}
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div className="grid gap-2">
                  <Label htmlFor={`pos-pay-amount-${index}`}>{t('pos.amount')}</Label>
                  <MoneyInput
                    id={`pos-pay-amount-${index}`}
                    className="h-12 text-lg"
                    value={maskDecimal(line.amount, 2)}
                    onChange={(event) => setLines((current) => current.map((item) => item.key === line.key ? { ...item, amount: maskDecimal(event.target.value, 2) } : item))}
                  />
                </div>
                {selected?.kind === 'CASH' ? (
                  <div className="grid gap-2">
                    <Label htmlFor={`pos-received-${index}`}>{t('pos.received')}</Label>
                    <MoneyInput
                      id={`pos-received-${index}`}
                      className="h-12 text-lg"
                      value={maskDecimal(line.received, 2)}
                      onChange={(event) => setLines((current) => current.map((item) => item.key === line.key ? { ...item, received: maskDecimal(event.target.value, 2) } : item))}
                    />
                  </div>
                ) : null}
              </div>
              {selected?.kind === 'CASH' ? (
                <div className="flex flex-wrap gap-2" aria-label={t('pos.receivedShortcuts')}>
                  <Button
                    type="button"
                    size="lg"
                    variant="outline"
                    onClick={() => setLines((current) => current.map((item) => item.key === line.key ? { ...item, received: item.amount } : item))}
                  >
                    {t('pos.exactAmount')}
                  </Button>
                  {CASH_BILLS.map((bill) => (
                    <Button
                      key={bill}
                      type="button"
                      size="lg"
                      variant="outline"
                      onClick={() => setLines((current) => current.map((item) => item.key === line.key ? { ...item, received: bill.toFixed(2) } : item))}
                    >
                      {formatMoney(bill)}
                    </Button>
                  ))}
                </div>
              ) : null}
              {lines.length > 1 ? (
                <Button type="button" size="lg" variant="ghost" onClick={() => setLines((current) => current.filter((item) => item.key !== line.key))}>
                  {t('common.remove')}
                </Button>
              ) : null}
            </div>
          )
        })}
        <Button type="button" size="lg" variant="outline" onClick={() => {
          const unused = methods.find((method) => !lines.some((line) => line.paymentMethodId === method.id)) ?? methods[0]
          setLines((current) => [...current, {
            key: crypto.randomUUID(),
            paymentMethodId: unused?.id ?? '',
            amount: remaining > 0 ? remaining.toFixed(2) : '0.00',
            received: remaining > 0 ? remaining.toFixed(2) : '0.00',
          }])
        }}>
          {t('pos.addPayment')}
        </Button>
        <p className={cn('text-2xl font-semibold tabular-nums', remaining !== 0 && 'text-destructive')}>
          {t('pos.remaining')}: {formatMoney(remaining)}
        </p>
        {cashChange > 0 ? <p className="text-3xl font-semibold tabular-nums">{t('pos.change')}: {formatMoney(cashChange)}</p> : null}
      </div>
      <DialogFooter>
        <Button type="button" size="lg" variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" size="touch" disabled={!lines[0]?.paymentMethodId || pending || total <= 0 || remaining !== 0}>
          {t('pos.finish')}
        </Button>
      </DialogFooter>
    </form>
  )
}

function ReceiptDialog({
  open, sale, hasPin, onClose, onConfirmPix, confirming, canCancel, onCancel, cancelling,
}: {
  open: boolean
  sale: Sale | null
  hasPin: boolean
  onClose: () => void
  onConfirmPix: (id: string) => void
  confirming: boolean
  canCancel: boolean
  onCancel: (reason: string, pin?: string) => void
  cancelling: boolean
}) {
  return (
    <Dialog open={open && Boolean(sale)} onOpenChange={(next) => { if (!next) onClose() }}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto">
        {sale ? (
          <ReceiptBody
            key={sale.id + sale.status}
            sale={sale}
            hasPin={hasPin}
            onClose={onClose}
            onConfirmPix={onConfirmPix}
            confirming={confirming}
            canCancel={canCancel}
            onCancel={onCancel}
            cancelling={cancelling}
          />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function ReceiptBody({
  sale, hasPin, onClose, onConfirmPix, confirming, canCancel, onCancel, cancelling,
}: {
  sale: Sale
  hasPin: boolean
  onClose: () => void
  onConfirmPix: (id: string) => void
  confirming: boolean
  canCancel: boolean
  onCancel: (reason: string, pin?: string) => void
  cancelling: boolean
}) {
  const { t } = useTranslation()
  const [reason, setReason] = React.useState('')
  const [operationPin, setOperationPin] = React.useState('')
  const [askingCancel, setAskingCancel] = React.useState(false)
  const pendingPix = sale.payments.find((payment) => payment.kind === 'PIX' && payment.status === 'PENDING')
  return (
    <>
      <DialogHeader>
        <DialogTitle>{t('pos.receiptTitle')} {sale.number}</DialogTitle>
        <DialogDescription>{t(`saleStatuses.${sale.status}`)}</DialogDescription>
      </DialogHeader>
      <div className="grid gap-2 text-sm">
        {sale.items.map((item) => (
          <div key={item.id} className="flex justify-between gap-2">
            <span>{item.quantity} × {item.displayName}</span>
            <span className="tabular-nums">{formatMoney(item.lineTotal)}</span>
          </div>
        ))}
        <div className="flex justify-between text-2xl font-semibold">
          <span>{t('pos.total')}</span>
          <span className="tabular-nums">{formatMoney(sale.total)}</span>
        </div>
        {asNumber(sale.changeAmount) > 0 ? (
          <div className="flex justify-between text-xl font-semibold">
            <span>{t('pos.change')}</span>
            <span className="tabular-nums">{formatMoney(sale.changeAmount)}</span>
          </div>
        ) : null}
        {canCancel && askingCancel ? (
          <div className="grid gap-2 pt-2">
            <div className="grid gap-2">
              <Label htmlFor="pos-cancel-reason">{t('pos.cancelReason')}</Label>
              <Input id="pos-cancel-reason" value={reason} onChange={(event) => setReason(event.target.value)} />
            </div>
            {hasPin ? (
              <div className="grid gap-2">
                <Label htmlFor="pos-cancel-pin">{t('pos.pin')}</Label>
                <Input id="pos-cancel-pin" value={operationPin} onChange={(event) => setOperationPin(event.target.value)} inputMode="numeric" autoComplete="off" />
              </div>
            ) : null}
          </div>
        ) : null}
      </div>
      <DialogFooter>
        {pendingPix ? (
          <Button type="button" size="lg" disabled={confirming} onClick={() => onConfirmPix(pendingPix.id)}>{t('pos.confirmPix')}</Button>
        ) : null}
        {canCancel && !askingCancel ? (
          <Button type="button" size="lg" variant="outline" onClick={() => setAskingCancel(true)}>
            {t('pos.cancelSale')}
          </Button>
        ) : null}
        {canCancel && askingCancel ? (
          <>
            <Button type="button" size="lg" variant="outline" onClick={() => { setAskingCancel(false); setReason(''); setOperationPin('') }}>
              {t('common.back')}
            </Button>
            <Button
              type="button"
              size="lg"
              variant="destructive"
              disabled={cancelling || !reason.trim() || (hasPin && !operationPin.trim())}
              onClick={() => onCancel(reason.trim(), operationPin.trim() || undefined)}
            >
              {t('pos.cancelSale')}
            </Button>
          </>
        ) : null}
        <Button type="button" size="lg" variant="outline" onClick={() => window.print()}>{t('pos.print')}</Button>
        <Button type="button" size="lg" onClick={onClose}>{t('common.close')}</Button>
      </DialogFooter>
    </>
  )
}
