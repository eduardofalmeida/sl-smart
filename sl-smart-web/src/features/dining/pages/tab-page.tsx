import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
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
import { cashApi, posApi, type PaymentMethod, type StoreItem } from '@/features/pos/api/pos-api'
import { formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { cn } from '@/lib/utils'
import { useMinWidth } from '@/lib/use-media-query'
import { useSessionStore } from '@/stores/session-store'
import { diningApi, diningKeys, type DiningTable, type Tab } from '../api/dining-api'
import { TabCheckTicket } from '../components/tab-check-ticket'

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
  const [selected, setSelected] = React.useState<string[]>([])
  const [payOpen, setPayOpen] = React.useState(false)
  const [transferOpen, setTransferOpen] = React.useState(false)
  const [received, setReceived] = React.useState('')
  const [layoutRef, wide] = useMinWidth(768)

  const tabQuery = useQuery({ queryKey: diningKeys.tab(tabId), queryFn: () => diningApi.getTab(tabId), enabled: Boolean(tabId) })
  const items = useQuery({
    queryKey: ['dining', 'catalog', search],
    queryFn: () => posApi.listItems(search, undefined, { page: 0, size: 40 }),
    staleTime: 0,
    refetchOnWindowFocus: true,
  })
  const methods = useQuery({ queryKey: ['dining', 'methods'], queryFn: cashApi.listMethods })
  const tables = useQuery({ queryKey: diningKeys.tables, queryFn: diningApi.listTables })
  const tab = tabQuery.data

  const invalidate = async (next?: Tab) => {
    await queryClient.invalidateQueries({ queryKey: diningKeys.tab(tabId) })
    await queryClient.invalidateQueries({ queryKey: diningKeys.tables })
    if (next && next.id !== tabId) navigate(`/comandas/${next.id}`)
  }

  const addItem = useMutation({
    mutationFn: (item: StoreItem) => diningApi.addItem(tabId, { variantId: item.variantId, quantity: '1' }),
    onSuccess: (next) => { toast.success(t('dining.itemAdded')); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })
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
    onSuccess: (next) => { toast.success(t('dining.closed')); setPayOpen(false); void invalidate(next) },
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
  const transfer = useMutation({
    mutationFn: (tableId: string) => diningApi.transfer(tabId, tableId),
    onSuccess: (next) => { toast.success(t('dining.transferred')); setTransferOpen(false); void invalidate(next) },
    onError: (error) => toastApiError(error),
  })

  const cash = methods.data?.find((method) => method.kind === 'CASH' && method.active)
  const pendingKitchen = tab?.items.filter((item) => item.sendToKitchen && item.status === 'PENDING') ?? []
  const open = tab && (tab.status === 'OPEN' || tab.status === 'AWAITING_PAYMENT')
  const printable = (tab?.items.filter((item) => item.status !== 'CANCELLED').length ?? 0) > 0

  function toggle(id: string) {
    setSelected((current) => current.includes(id) ? current.filter((item) => item !== id) : [...current, id])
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
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
          {(items.data?.content ?? []).map((item) => (
            <button
              key={item.variantId}
              type="button"
              disabled={!open}
              onClick={() => addItem.mutate(item)}
              className="rounded-lg border bg-card p-3 text-left focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
            >
              <span className="block font-medium">{item.displayName}</span>
              <span className="text-sm text-muted-foreground">{formatMoney(item.price)}</span>
            </button>
          ))}
        </div>
      </section>
      <aside className="flex flex-col gap-3 rounded-lg border bg-card p-4">
        <h2 className="font-semibold">{t('dining.title')}</h2>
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
                  <span className="text-muted-foreground">{item.quantity} · {t(`dining.itemStatuses.${item.status}`)}</span>
                </label>
              </div>
              <span>{formatMoney(item.lineTotal)}</span>
            </li>
          ))}
        </ul>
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
          <p>{formatMoney(tab.total)}</p>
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

function destinationsFor(tab: Tab, tables: DiningTable[] | undefined) {
  return (tables ?? []).filter((table) =>
    table.active
    && table.id !== tab.tableId
    && (table.status === 'FREE' || table.status === 'RESERVED'),
  )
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
                <Badge variant={table.status === 'RESERVED' ? 'secondary' : 'success'}>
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
