import * as React from 'react'
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { SlidersHorizontal } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input, MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import type { Customer } from '@/features/customers/api/customers-api'
import { CustomerLinkPicker } from '@/features/customers/components/customer-link-picker'
import { cashApi, posApi, posKeys, type AddonGroup, type PaymentMethod, type StoreItem } from '@/features/pos/api/pos-api'
import { AddonDialog } from '@/features/pos/components/addon-dialog'
import { CategoryFilter } from '@/features/pos/components/category-filter'
import { ProductTile } from '@/features/pos/components/product-tile'
import { requiresAddonChoice, visibleAddonGroups } from '@/features/pos/pos-catalog'
import { formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { cn } from '@/lib/utils'
import { useMinWidth } from '@/lib/use-media-query'
import { useSessionStore } from '@/stores/session-store'
import { diningApi, diningKeys, type DiningTable, type Tab } from '../api/dining-api'
import { ServiceFeeDialog } from '../components/service-fee-dialog'
import { MoveItemsDialog } from '../components/move-items-dialog'
import { formatPercent, hasServiceFee } from '../components/service-fee-value'
import { TabCheckTicket } from '../components/tab-check-ticket'
import { notifyStockWarnings } from '@/features/inventory/stock-warnings'

const CATALOG_PAGE_SIZE = 40

interface ItemChoice {
  item: StoreItem
  groups: AddonGroup[]
  ingredients?: string[]
}

export function TabPage() {
  const { t } = useTranslation()
  const { tabId = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { user } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const storeName = user?.stores.find((store) => store.id === activeStoreId)?.name
    ?? user?.stores[0]?.name
    ?? user?.tenant?.tradeName
    ?? t('common.appName')
  const [search, setSearch] = React.useState('')
  const [debouncedSearch, setDebouncedSearch] = React.useState('')
  const [categoryId, setCategoryId] = React.useState<string>()
  const [choice, setChoice] = React.useState<ItemChoice | null>(null)
  const [selected, setSelected] = React.useState<string[]>([])
  const [payOpen, setPayOpen] = React.useState(false)
  const [transferOpen, setTransferOpen] = React.useState(false)
  const [moveOpen, setMoveOpen] = React.useState(false)
  const [customerOpen, setCustomerOpen] = React.useState(false)
  const [serviceFeeOpen, setServiceFeeOpen] = React.useState(false)
  const [received, setReceived] = React.useState('')
  const [layoutRef, wide] = useMinWidth(768)

  const tabQuery = useQuery({ queryKey: diningKeys.tab(tabId), queryFn: () => diningApi.getTab(tabId), enabled: Boolean(tabId) })
  React.useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search), 200)
    return () => window.clearTimeout(timer)
  }, [search])
  const categories = useQuery({ queryKey: posKeys.categories, queryFn: posApi.categories, staleTime: 60_000 })
  const items = useInfiniteQuery({
    queryKey: ['dining', 'catalog', debouncedSearch, categoryId],
    queryFn: ({ pageParam }) => posApi.listItems(debouncedSearch, categoryId, { page: pageParam, size: CATALOG_PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const catalog = items.data?.pages.flatMap((page) => page.content) ?? []
  const methods = useQuery({ queryKey: ['dining', 'methods'], queryFn: cashApi.listMethods })
  const tables = useQuery({ queryKey: diningKeys.tables, queryFn: diningApi.listTables })
  const tab = tabQuery.data

  const invalidate = async (next?: Tab) => {
    await queryClient.invalidateQueries({ queryKey: diningKeys.tab(tabId) })
    await queryClient.invalidateQueries({ queryKey: diningKeys.tables })
    if (next && next.id !== tabId) navigate(`/comandas/${next.id}`)
  }

  const addItem = useMutation({
    mutationFn: ({ item, addonIds, notes }: { item: StoreItem; addonIds: string[]; notes?: string }) =>
      diningApi.addItem(tabId, {
        variantId: item.variantId,
        quantity: '1',
        addonIds,
        ...(notes ? { notes } : {}),
      }),
    onSuccess: (next) => { toast.success(t('dining.itemAdded')); setChoice(null); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })

  const loadDetail = async (item: StoreItem): Promise<{ groups: AddonGroup[]; ingredients: string[] } | null> => {
    try {
      const detail = await queryClient.fetchQuery({
        queryKey: posKeys.item(item.variantId),
        queryFn: () => posApi.item(item.variantId),
        staleTime: 60_000,
      })
      return { groups: visibleAddonGroups(detail.addonGroups), ingredients: detail.ingredients ?? [] }
    } catch (error) {
      toastApiError(error)
      return null
    }
  }

  /** Toque rápido: lança direto, salvo quando há complemento obrigatório. */
  const quickAdd = async (item: StoreItem) => {
    const detail = await loadDetail(item)
    if (!detail) return
    if (requiresAddonChoice(detail.groups)) {
      setChoice({ item, ...detail })
      return
    }
    addItem.mutate({ item, addonIds: [] })
  }

  /** Abre complementos opcionais e observação antes de lançar. */
  const customize = async (item: StoreItem) => {
    const detail = await loadDetail(item)
    if (detail) setChoice({ item, ...detail })
  }
  const send = useMutation({
    mutationFn: (itemIds: string[]) => diningApi.send(tabId, itemIds),
    onSuccess: (next) => { toast.success(t('dining.sent')); setSelected([]); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
  const check = useMutation({
    mutationFn: () => diningApi.requestCheck(tabId),
    onSuccess: (next) => { toast.success(t('dining.checkRequested')); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
  const close = useMutation({
    mutationFn: (payload: Record<string, unknown>) => diningApi.close(tabId, payload, crypto.randomUUID()),
    onSuccess: (next) => {
      toast.success(t('dining.closed'))
      notifyStockWarnings(t, next.sale?.stockWarnings)
      setPayOpen(false)
      void invalidate(next)
    },
    onError: (error) => toastApiError(error),
  })
  const split = useMutation({
    mutationFn: () => diningApi.split(tabId, selected),
    onSuccess: (next) => { toast.success(t('dining.split')); setSelected([]); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
  const resume = useMutation({
    mutationFn: () => diningApi.resume(tabId),
    onSuccess: (next) => { toast.success(t('dining.resumed')); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
  const cancelTab = useMutation({
    mutationFn: () => diningApi.cancel(tabId),
    onSuccess: (next) => { toast.success(t('dining.cancelled')); void invalidate(next); navigate('/comandas') },
    onError: (error) => toastApiError(error),
  })
  const cancelItem = useMutation({
    mutationFn: (itemId: string) => diningApi.cancelItem(tabId, itemId),
    onSuccess: (next) => { toast.success(t('dining.itemCancelled')); setSelected([]); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
  const moveItems = useMutation({
    mutationFn: (targetTabId: string) => diningApi.moveItems(tabId, targetTabId, selected),
    onSuccess: (next) => {
      toast.success(t('dining.move.done'))
      setSelected([])
      setMoveOpen(false)
      void invalidate(next)
      void tables.refetch()
    },
    onError: (error) => toastApiError(error),
  })
  const transfer = useMutation({
    mutationFn: (tableId: string) => diningApi.transfer(tabId, tableId),
    onSuccess: (next) => { toast.success(t('dining.transferred')); setTransferOpen(false); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })

  const linkCustomer = useMutation({
    mutationFn: (customerId: string | null) => diningApi.linkCustomer(tabId, customerId),
    onSuccess: (next) => {
      toast.success(next.customerId ? t('dining.customerLinked') : t('dining.customerUnlinked'))
      setCustomerOpen(false)
      queryClient.setQueryData(diningKeys.tab(tabId), next)
    },
    onError: (error) => toastApiError(error),
  })

  const cash = methods.data?.find((method) => method.kind === 'CASH' && method.active)
  const pendingKitchen = tab?.items.filter((item) => item.sendToKitchen && item.status === 'PENDING') ?? []
  const open = tab && (tab.status === 'OPEN' || tab.status === 'AWAITING_PAYMENT')
  const printable = (tab?.items.filter((item) => item.status !== 'CANCELLED').length ?? 0) > 0

  function toggle(id: string) {
    setSelected((current) => current.includes(id) ? current.filter((item) => item !== id) : [...current, id])
  }

  function openMove() {
    window.setTimeout(() => {
      setMoveOpen(true)
      void tables.refetch()
    }, 0)
  }

  function openTransfer() {
    // O mesmo clique que fecha o menu descartava o diálogo se ele abrisse na hora.
    window.setTimeout(() => {
      setTransferOpen(true)
      void tables.refetch()
    }, 0)
  }

  function pay(method: PaymentMethod) {
    if (!tab) return
    const amount = String(tab.total)
    close.mutate({
      payments: [{
        paymentMethodId: method.id,
        amount,
        receivedAmount: method.kind === 'CASH' ? (parseDecimal(received) ?? amount) : undefined,
      }],
    })
  }

  if (tabQuery.isError) return <QueryError error={tabQuery.error} onRetry={() => void tabQuery.refetch()} />
  if (!tab) return <p className="text-sm text-muted-foreground">{t('common.loading')}</p>

  return (
    <div ref={layoutRef} className={cn('grid gap-4', wide ? 'grid-cols-[minmax(0,1fr)_22rem]' : 'pb-28')}>
      <section className="flex min-h-0 flex-col gap-3">
        <div>
          <Link to="/comandas" className="text-sm text-muted-foreground underline-offset-2 hover:underline">{t('dining.title')}</Link>
          <PageHeader
            title={`${tab.number}${tab.tableName ? ` · ${tab.tableName}` : ''}`}
            actions={<Badge>{t(`dining.tabStatuses.${tab.status}`)}</Badge>}
          />
        </div>
        <Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder={t('dining.catalog')} aria-label={t('dining.catalog')} />
        {categories.data && categories.data.length > 0 ? (
          <CategoryFilter categories={categories.data} value={categoryId} onChange={setCategoryId} />
        ) : null}
        {items.isError ? <QueryError error={items.error} onRetry={() => void items.refetch()} /> : null}
        {items.isPending ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {!items.isPending && !items.isError && catalog.length === 0 ? (
          <p className="text-sm text-muted-foreground">{t('pos.noItems')}</p>
        ) : null}
        <div className="grid grid-cols-[repeat(auto-fill,minmax(9.25rem,1fr))] gap-2">
          {catalog.map((item) => (
            <div key={item.variantId} className="flex min-w-0 items-start gap-1">
              <ProductTile item={item} disabled={!open || addItem.isPending} onSelect={(picked) => void quickAdd(picked)} photoSlot />
              <Button
                type="button"
                size="icon"
                variant="ghost"
                className="size-11 shrink-0"
                disabled={!open || addItem.isPending}
                aria-label={t('dining.itemOptions', { name: item.displayName })}
                onClick={() => void customize(item)}
              >
                <SlidersHorizontal />
              </Button>
            </div>
          ))}
        </div>
        {items.hasNextPage ? (
          <Button type="button" variant="outline" disabled={items.isFetchingNextPage} onClick={() => void items.fetchNextPage()}>
            {items.isFetchingNextPage ? t('common.loading') : t('pos.loadMore')}
          </Button>
        ) : null}
      </section>
      <aside className="flex flex-col gap-3 rounded-lg border bg-card p-4">
        <h2 className="font-semibold">{t('dining.title')}</h2>
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border p-2 text-sm">
          <div className="min-w-0">
            <p className="text-xs text-muted-foreground">{t('dining.customer')}</p>
            <p className="truncate font-medium">{tab.customerName ?? t('dining.noCustomer')}</p>
          </div>
          {open ? (
            <div className="flex gap-1">
              <Button type="button" size="sm" variant="outline" onClick={() => setCustomerOpen(true)}>
                {tab.customerId ? t('dining.changeCustomer') : t('dining.linkCustomer')}
              </Button>
              {tab.customerId ? (
                <Button type="button" size="sm" variant="ghost" disabled={linkCustomer.isPending} onClick={() => linkCustomer.mutate(null)}>
                  {t('dining.unlinkCustomer')}
                </Button>
              ) : null}
            </div>
          ) : null}
        </div>
        {tab.items.length === 0 ? <p className="text-sm text-muted-foreground">{t('dining.emptyItems')}</p> : null}
        <ul className="flex flex-col gap-2">
          {tab.items.map((item) => (
            <li key={item.id} className="flex items-start justify-between gap-2 text-sm">
              <div className="flex min-w-0 items-start gap-2">
                <Checkbox
                  id={`item-${item.id}`}
                  aria-label={item.displayName}
                  checked={selected.includes(item.id)}
                  onCheckedChange={() => toggle(item.id)}
                  disabled={item.status === 'CANCELLED' || item.billed}
                />
                <label htmlFor={`item-${item.id}`} className="min-w-0">
                  <span className="block font-medium">{item.displayName}</span>
                  {item.addons.length > 0 ? (
                    <span className="block text-xs text-muted-foreground">{item.addons.map((addon) => addon.name).join(', ')}</span>
                  ) : null}
                  {item.notes ? (
                    <span className="block text-xs text-muted-foreground">{t('dining.notes')}: {item.notes}</span>
                  ) : null}
                  <span className="text-muted-foreground">{item.quantity} · {t(`dining.itemStatuses.${item.status}`)}</span>
                </label>
              </div>
              <span>{formatMoney(item.lineTotal)}</span>
            </li>
          ))}
        </ul>
        <TabTotals tab={tab} canChange={Boolean(open)} onChangeServiceFee={() => setServiceFeeOpen(true)} />
        {wide ? <p className="text-right text-lg font-semibold">{formatMoney(tab.total)}</p> : null}
        {open && wide ? (
          <div className="flex flex-col gap-2">
            <Button disabled={!pendingKitchen.length || send.isPending} onClick={() => send.mutate(pendingKitchen.map((item) => item.id))}>{t('dining.sendKitchen')}</Button>
            {tab.status === 'AWAITING_PAYMENT' ? (
              <Button variant="outline" onClick={() => resume.mutate()} disabled={resume.isPending}>{t('dining.resumeTab')}</Button>
            ) : (
              <Button variant="outline" onClick={() => check.mutate()} disabled={tab.status !== 'OPEN'}>{t('dining.requestCheck')}</Button>
            )}
            <Button variant="outline" onClick={() => setPayOpen(true)}>{t('dining.closeTab')}</Button>
          </div>
        ) : null}
        {open && !wide ? (
          tab.status === 'AWAITING_PAYMENT' ? (
            <Button variant="outline" onClick={() => resume.mutate()} disabled={resume.isPending}>{t('dining.resumeTab')}</Button>
          ) : (
            <Button variant="outline" onClick={() => check.mutate()} disabled={tab.status !== 'OPEN'}>{t('dining.requestCheck')}</Button>
          )
        ) : null}
        {open ? (
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button type="button" variant="ghost">{t('dining.moreActions')}</Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem disabled={selected.length === 0} onSelect={() => split.mutate()}>{t('dining.splitAction')}</DropdownMenuItem>
              <DropdownMenuItem disabled={selected.length !== 1} onSelect={() => { const itemId = selected[0]; if (itemId) cancelItem.mutate(itemId) }}>{t('dining.cancelItem')}</DropdownMenuItem>
              <DropdownMenuItem disabled={selected.length === 0} onSelect={() => openMove()}>{t('dining.move.action')}</DropdownMenuItem>
              <DropdownMenuItem onSelect={() => openTransfer()}>{t('dining.transfer')}</DropdownMenuItem>
              <DropdownMenuItem destructive disabled={cancelTab.isPending} onSelect={() => cancelTab.mutate()}>{t('dining.cancelTab')}</DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        ) : null}
        {printable ? (
          <Button type="button" variant="outline" onClick={() => window.print()}>{t('dining.printCheck')}</Button>
        ) : null}
      </aside>
      <TabCheckTicket tab={tab} storeName={storeName} />

      {!wide && open ? (
        <div className="fixed inset-x-0 bottom-0 z-30 flex items-center gap-2 border-t bg-card p-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]">
          <div className="min-w-0 flex-1">
            <p className="text-sm text-muted-foreground">{t('pos.total')}</p>
            <p className="text-2xl font-semibold tabular-nums">{formatMoney(tab.total)}</p>
          </div>
          <Button className="h-11" disabled={!pendingKitchen.length || send.isPending} onClick={() => send.mutate(pendingKitchen.map((item) => item.id))}>
            {t('dining.sendKitchen')}
          </Button>
          <Button className="h-11" variant="outline" onClick={() => setPayOpen(true)}>{t('dining.closeTab')}</Button>
        </div>
      ) : null}

      <Dialog open={payOpen} onOpenChange={setPayOpen}>
        <DialogContent sheetOnCompact aria-describedby={undefined}>
          <DialogHeader><DialogTitle>{t('dining.closeTab')}</DialogTitle></DialogHeader>
          <TabTotals tab={tab} canChange={false} onChangeServiceFee={() => undefined} />
          <p className="text-lg font-semibold">{formatMoney(tab.total)}</p>
          {cash ? (
            <div className="grid gap-1.5">
              <Label htmlFor="received">{t('cash.kinds.CASH')}</Label>
              <MoneyInput id="received" value={maskDecimal(received, 2)} onChange={(event) => setReceived(maskDecimal(event.target.value, 2))} />
            </div>
          ) : null}
          <DialogFooter>
            {(methods.data ?? []).filter((method) => method.active).map((method) => (
              <Button key={method.id} type="button" onClick={() => pay(method)} disabled={close.isPending}>
                {method.name}
              </Button>
            ))}
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {hasServiceFee(tab) ? (
        <ServiceFeeDialog
          tab={tab}
          open={serviceFeeOpen}
          onOpenChange={setServiceFeeOpen}
          onDone={(next) => queryClient.setQueryData(diningKeys.tab(tabId), next)}
        />
      ) : null}

      <TabCustomerDialog
        // Nova montagem a cada abertura: a busca e o cadastro rápido começam vazios.
        key={customerOpen ? 'customer-open' : 'customer-closed'}
        open={customerOpen}
        onOpenChange={setCustomerOpen}
        pending={linkCustomer.isPending}
        onLink={(customer) => linkCustomer.mutate(customer.id)}
      />

      <AddonDialog
        choice={
          choice
            ? {
                key: choice.item.variantId,
                title: choice.item.displayName,
                groups: choice.groups,
                ingredients: choice.ingredients,
                initialIds: [],
              }
            : null
        }
        withNotes
        confirmLabel={t('dining.addToTab')}
        onClose={() => setChoice(null)}
        onConfirm={(addonIds, notes) => {
          if (choice) addItem.mutate({ item: choice.item, addonIds, notes })
        }}
      />

      <MoveItemsDialog
        open={moveOpen}
        onOpenChange={setMoveOpen}
        tab={tab}
        count={selected.length}
        tables={tables.data}
        pending={moveItems.isPending}
        onMove={(targetTabId) => moveItems.mutate(targetTabId)}
      />

      <TransferDialog
        open={transferOpen}
        onOpenChange={setTransferOpen}
        tab={tab}
        tables={tables.data}
        loading={tables.isPending}
        failed={tables.isError}
        onRetry={() => void tables.refetch()}
        pending={transfer.isPending}
        onTransfer={(tableId) => transfer.mutate(tableId)}
      />
    </div>
  )
}

/** Subtotal, ajustes e taxa de serviço da comanda (D-124). */
function TabTotals({ tab, canChange, onChangeServiceFee }: { tab: Tab; canChange: boolean; onChangeServiceFee: () => void }) {
  const { t } = useTranslation()
  const discount = Number(tab.discountAmount ?? 0)
  const surcharge = Number(tab.surchargeAmount ?? 0)
  if (!hasServiceFee(tab) && discount === 0 && surcharge === 0) return null
  return (
    <dl className="grid gap-1 border-t pt-2 text-sm">
      <div className="flex justify-between gap-2">
        <dt className="text-muted-foreground">{t('dining.ticket.subtotal')}</dt>
        <dd className="tabular-nums">{formatMoney(tab.subtotal)}</dd>
      </div>
      {discount > 0 ? (
        <div className="flex justify-between gap-2">
          <dt className="text-muted-foreground">{t('dining.ticket.discount')}</dt>
          <dd className="tabular-nums">-{formatMoney(tab.discountAmount)}</dd>
        </div>
      ) : null}
      {surcharge > 0 ? (
        <div className="flex justify-between gap-2">
          <dt className="text-muted-foreground">{t('dining.ticket.surcharge')}</dt>
          <dd className="tabular-nums">{formatMoney(tab.surchargeAmount)}</dd>
        </div>
      ) : null}
      {hasServiceFee(tab) ? (
        <div className="flex flex-wrap items-center justify-between gap-2">
          <dt className="text-muted-foreground">
            {t('dining.serviceFee.line', { percent: formatPercent(tab.serviceFeePercent) })}
            {tab.serviceFeeWaived ? ` · ${t('dining.serviceFee.waived')}` : null}
          </dt>
          <dd className="flex items-center gap-2">
            <span className={cn('tabular-nums', tab.serviceFeeWaived && 'text-muted-foreground line-through')}>
              {formatMoney(tab.serviceFeeWaived ? 0 : tab.serviceFeeAmount)}
            </span>
            {canChange ? (
              <Button type="button" size="sm" variant="ghost" onClick={onChangeServiceFee}>
                {tab.serviceFeeWaived ? t('dining.serviceFee.restore') : t('dining.serviceFee.remove')}
              </Button>
            ) : null}
          </dd>
        </div>
      ) : null}
    </dl>
  )
}

function TabCustomerDialog({
  open,
  onOpenChange,
  pending,
  onLink,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  pending: boolean
  onLink: (customer: Customer) => void
}) {
  const { t } = useTranslation()
  const [customer, setCustomer] = React.useState<Customer | null>(null)
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent sheetOnCompact>
        <DialogHeader>
          <DialogTitle>{t('dining.linkCustomer')}</DialogTitle>
          <DialogDescription>{t('dining.customerHint')}</DialogDescription>
        </DialogHeader>
        <CustomerLinkPicker
          id="tab-customer"
          value={customer}
          onChange={setCustomer}
          onCreated={onLink}
        />
        <DialogFooter>
          <Button type="button" disabled={!customer || pending} onClick={() => { if (customer) onLink(customer) }}>
            {t('dining.linkCustomer')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

const TRANSFER_BADGE = {
  FREE: 'success',
  OCCUPIED: 'warning',
  AWAITING_PAYMENT: 'info',
  RESERVED: 'secondary',
} as const

function destinationsFor(tab: Tab, tables: DiningTable[] | undefined) {
  // A mesa ocupada também recebe a comanda: ela passa a ter mais uma (D-125).
  return (tables ?? []).filter((table) => table.active && table.id !== tab.tableId)
}

function TransferDialog({
  open,
  onOpenChange,
  tab,
  tables,
  loading,
  failed,
  onRetry,
  pending,
  onTransfer,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  tab: Tab
  tables: DiningTable[] | undefined
  loading: boolean
  failed: boolean
  onRetry: () => void
  pending: boolean
  onTransfer: (tableId: string) => void
}) {
  const { t } = useTranslation()
  const destinations = destinationsFor(tab, tables)
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent sheetOnCompact>
        <DialogHeader>
          <DialogTitle>{t('dining.transfer')}</DialogTitle>
          <DialogDescription>
            {tab.tableName
              ? t('dining.transferFrom', { number: tab.number, from: tab.tableName })
              : t('dining.transferLoose', { number: tab.number })}
          </DialogDescription>
        </DialogHeader>
        {loading ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {failed ? (
          <Button type="button" variant="outline" onClick={onRetry}>{t('common.retry')}</Button>
        ) : null}
        {!loading && !failed && destinations.length === 0 ? (
          <p className="text-sm text-muted-foreground">{t('dining.transferEmpty')}</p>
        ) : null}
        {!loading && !failed && destinations.length > 0 ? (
          <div className="grid gap-2">
            {destinations.map((table) => (
              <Button
                key={table.id}
                type="button"
                variant="outline"
                className="h-auto justify-between py-3"
                disabled={pending}
                onClick={() => onTransfer(table.id)}
              >
                <span className="text-left">
                  <span className="block font-medium">{table.name}</span>
                  <span className="text-xs font-normal text-muted-foreground">{t('dining.transferSeats', { count: table.seats })}</span>
                </span>
                <Badge variant={TRANSFER_BADGE[table.status]}>
                  {t(`dining.tableStatuses.${table.status}`)}
                </Badge>
              </Button>
            ))}
          </div>
        ) : null}
      </DialogContent>
    </Dialog>
  )
}
