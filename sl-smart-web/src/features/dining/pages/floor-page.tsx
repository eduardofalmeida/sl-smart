import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { EmptyState } from '@/components/feedback/empty-state'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatMoney } from '@/lib/format'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import type { Customer } from '@/features/customers/api/customers-api'
import { CustomerLinkPicker } from '@/features/customers/components/customer-link-picker'
import { diningApi, diningKeys, type DiningTable } from '../api/dining-api'
import { ServiceFeeSettingsDialog } from '../components/service-fee-settings-dialog'
import { TableTabsDialog } from '../components/table-tabs-dialog'
import { useStoreRealtime } from '../hooks/use-store-realtime'

function useDesktopFloor() {
  const query = '(min-width: 1024px) and (pointer: fine)'
  return React.useSyncExternalStore(
    (onChange) => {
      const media = window.matchMedia(query)
      media.addEventListener('change', onChange)
      return () => media.removeEventListener('change', onChange)
    },
    () => window.matchMedia(query).matches,
    () => false,
  )
}

const STATUS_VARIANT = {
  FREE: 'success',
  OCCUPIED: 'warning',
  AWAITING_PAYMENT: 'info',
  RESERVED: 'secondary',
} as const

export function FloorPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const [serviceFeeOpen, setServiceFeeOpen] = React.useState(false)
  const [openTable, setOpenTable] = React.useState<DiningTable | null>(null)
  const [tabsTable, setTabsTable] = React.useState<DiningTable | null>(null)
  const [guestName, setGuestName] = React.useState('')
  const [newTable, setNewTable] = React.useState(false)
  const [standalone, setStandalone] = React.useState(false)
  const [name, setName] = React.useState('')
  const [seats, setSeats] = React.useState('4')
  const [covers, setCovers] = React.useState('2')
  const [customer, setCustomer] = React.useState<Customer | null>(null)

  const tables = useQuery({ queryKey: diningKeys.tables, queryFn: diningApi.listTables })
  const refresh = React.useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: diningKeys.tables })
    void queryClient.invalidateQueries({ queryKey: diningKeys.tabs() })
  }, [queryClient])
  useStoreRealtime('floor', refresh)

  const createTable = useMutation({
    mutationFn: () => diningApi.createTable({ name, seats: Number(seats) || 1 }),
    onSuccess: () => {
      toast.success(t('dining.tableCreated'))
      setNewTable(false)
      setName('')
      refresh()
    },
    onError: (error) => toastApiError(error),
  })
  const openTab = useMutation({
    mutationFn: (payload: Record<string, unknown>) => diningApi.open(payload),
    onSuccess: (tab) => {
      toast.success(t('dining.opened'))
      setOpenTable(null)
      setStandalone(false)
      setCustomer(null)
      setGuestName('')
      navigate(`/comandas/${tab.id}`)
    },
    onError: (error) => toastApiError(error),
  })
  const reserve = useMutation({
    mutationFn: (id: string) => diningApi.reserve(id),
    onSuccess: () => { toast.success(t('dining.reserved')); refresh() },
    onError: (error) => toastApiError(error),
  })
  const unreserve = useMutation({
    mutationFn: (id: string) => diningApi.unreserve(id),
    onSuccess: () => { toast.success(t('dining.unreserved')); refresh() },
    onError: (error) => toastApiError(error),
  })

  function onTable(table: DiningTable) {
    if (!table.active) return
    // Mesa com comandas abertas mostra todas elas; dali se abre outra comanda na mesma mesa (D-125).
    if ((table.openTabCount ?? 0) > 0) {
      setTabsTable(table)
      return
    }
    if (table.status === 'RESERVED') {
      unreserve.mutate(table.id)
      return
    }
    setOpenTable(table)
    setCovers(String(table.seats))
  }

  const desktop = useDesktopFloor()
  const activeTables = (tables.data ?? []).filter((table) => table.active)
  const canvasWidth = Math.max(640, ...activeTables.map((table) => table.posX + 160))
  const canvasHeight = Math.max(480, ...activeTables.map((table) => table.posY + 140))

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title={t('dining.title')}
        description={t('dining.map')}
        actions={
          <>
            <Button variant="outline" onClick={() => setStandalone(true)}>{t('dining.newTab')}</Button>
            {can(PERMISSIONS.settingsManage) ? (
              <>
                <Button variant="outline" onClick={() => setServiceFeeOpen(true)}>{t('dining.serviceFee.settingsAction')}</Button>
                <Button onClick={() => setNewTable(true)}>{t('dining.newTable')}</Button>
              </>
            ) : null}
          </>
        }
      />
      {can(PERMISSIONS.settingsManage) ? (
        <ServiceFeeSettingsDialog open={serviceFeeOpen} onOpenChange={setServiceFeeOpen} />
      ) : null}
      <div className="flex flex-wrap gap-2" aria-label={t('dining.legend')}>
        {(Object.keys(STATUS_VARIANT) as Array<keyof typeof STATUS_VARIANT>).map((status) => (
          <Badge key={status} variant={STATUS_VARIANT[status]}>{t(`dining.tableStatuses.${status}`)}</Badge>
        ))}
      </div>
      <p className="text-xs text-muted-foreground">{t('dining.reserveHint')}</p>
      {tables.isError ? <QueryError error={tables.error} onRetry={() => void tables.refetch()} /> : null}
      {tables.data?.length === 0 ? (
        <EmptyState title={t('dining.emptyTables')} />
      ) : (
        <>
          {desktop ? null : (
          <div className="grid gap-3 sm:grid-cols-2">
            {activeTables.map((table) => (
              <div key={table.id} className="grid gap-1">
                <button
                  type="button"
                  onClick={() => onTable(table)}
                  className="flex min-h-24 flex-col items-center justify-center gap-1 rounded-lg border bg-card p-3 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  <span className="font-semibold">{table.name}</span>
                  <Badge variant={STATUS_VARIANT[table.status]}>{t(`dining.tableStatuses.${table.status}`)}</Badge>
                  <TableSummary table={table} />
                </button>
                {table.status === 'FREE' ? (
                  <button
                    type="button"
                    className="flex h-11 items-center justify-center rounded-lg border bg-card px-3 text-sm font-medium focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                    onClick={() => reserve.mutate(table.id)}
                  >
                    {t('dining.reserve')}
                  </button>
                ) : null}
              </div>
            ))}
          </div>
          )}
          {desktop ? (
          <div className="overflow-auto rounded-lg border bg-muted/30">
            <div
              className="relative bg-[radial-gradient(circle,var(--color-border)_1px,transparent_1px)] bg-[size:24px_24px]"
              style={{ width: canvasWidth, height: canvasHeight }}
            >
              {activeTables.map((table) => (
                <div key={table.id} className="absolute" style={{ left: table.posX, top: table.posY }}>
                  <button
                    type="button"
                    onClick={() => onTable(table)}
                    onContextMenu={(event) => {
                      event.preventDefault()
                      if (table.status === 'FREE') reserve.mutate(table.id)
                    }}
                    className="flex h-24 w-28 flex-col items-center justify-center rounded-lg border bg-card focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                  >
                    <span className="font-semibold">{table.name}</span>
                    <Badge variant={STATUS_VARIANT[table.status]}>{t(`dining.tableStatuses.${table.status}`)}</Badge>
                    <TableSummary table={table} />
                  </button>
                  {table.status === 'FREE' ? (
                    <button
                      type="button"
                      className="mt-1 flex h-8 w-28 items-center justify-center rounded-lg border bg-card px-2 text-xs font-medium focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                      onClick={() => reserve.mutate(table.id)}
                    >
                      {t('dining.reserve')}
                    </button>
                  ) : null}
                </div>
              ))}
            </div>
          </div>
          ) : null}
        </>
      )}

      <TableTabsDialog
        table={tabsTable}
        onOpenChange={(open) => { if (!open) setTabsTable(null) }}
        onNewTab={(table) => {
          setTabsTable(null)
          setCovers('1')
          setOpenTable(table)
        }}
      />

      <Dialog open={Boolean(openTable)} onOpenChange={(open) => { if (!open) { setOpenTable(null); setCustomer(null); setGuestName('') } }}>
        <DialogContent aria-describedby={undefined}>
          <form
            className="grid gap-3"
            onSubmit={(event) => {
              event.preventDefault()
              if (!openTable) return
              openTab.mutate({
                type: 'TABLE',
                tableId: openTable.id,
                covers: Number(covers) || 1,
                customerId: customer?.id,
                guestName: guestName.trim() || undefined,
              })
            }}
          >
            <DialogHeader>
              <DialogTitle>
                {(openTable?.openTabCount ?? 0) > 0 ? t('dining.table.newTabOn', { name: openTable?.name }) : `${t('dining.openTable')} ${openTable?.name ?? ''}`}
              </DialogTitle>
            </DialogHeader>
            <div className="grid gap-1.5">
              <Label htmlFor="guest-name">{t('dining.table.guestName')}</Label>
              <Input id="guest-name" value={guestName} maxLength={120} onChange={(e) => setGuestName(e.target.value)} aria-describedby="guest-name-hint" />
              <p id="guest-name-hint" className="text-xs text-muted-foreground">{t('dining.table.guestNameHint')}</p>
            </div>
            <div className="grid gap-1.5">
              <Label htmlFor="covers">{t('dining.covers')}</Label>
              <Input id="covers" type="number" min={1} max={99} value={covers} onChange={(e) => setCovers(e.target.value)} />
            </div>
            <CustomerLinkPicker id="open-table-customer" value={customer} onChange={setCustomer} />
            {openTable?.qrToken ? (
              <p>
                <a href={`/mesa/${openTable.qrToken}`} target="_blank" rel="noreferrer" className="text-sm underline">
                  {t('dining.qrLink')}
                </a>
              </p>
            ) : null}
            <DialogFooter>
              <Button type="submit" disabled={openTab.isPending}>{t('dining.openTable')}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog open={newTable} onOpenChange={setNewTable}>
        <DialogContent aria-describedby={undefined}>
          <form
            className="grid gap-3"
            onSubmit={(event) => {
              event.preventDefault()
              createTable.mutate()
            }}
          >
            <DialogHeader><DialogTitle>{t('dining.newTable')}</DialogTitle></DialogHeader>
            <div className="grid gap-1.5">
              <Label htmlFor="table-name">{t('common.name')}</Label>
              <Input id="table-name" value={name} onChange={(e) => setName(e.target.value)} required />
            </div>
            <div className="grid gap-1.5">
              <Label htmlFor="seats">{t('dining.seats')}</Label>
              <Input id="seats" type="number" min={1} max={99} value={seats} onChange={(e) => setSeats(e.target.value)} />
            </div>
            <DialogFooter>
              <Button type="submit" disabled={createTable.isPending}>{t('common.save')}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog open={standalone} onOpenChange={(open) => { setStandalone(open); if (!open) setCustomer(null) }}>
        <DialogContent aria-describedby={undefined}>
          <form
            className="grid gap-3"
            onSubmit={(event) => {
              event.preventDefault()
              openTab.mutate({ type: 'STANDALONE', covers: Number(covers) || 1, customerId: customer?.id })
            }}
          >
            <DialogHeader><DialogTitle>{t('dining.newTab')}</DialogTitle></DialogHeader>
            <div className="grid gap-1.5">
              <Label htmlFor="covers-avulsa">{t('dining.covers')}</Label>
              <Input id="covers-avulsa" type="number" min={1} max={99} value={covers} onChange={(e) => setCovers(e.target.value)} />
            </div>
            <CustomerLinkPicker id="open-tab-customer" value={customer} onChange={setCustomer} />
            <DialogFooter>
              <Button type="submit" disabled={openTab.isPending}>{t('dining.newTab')}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  )
}

/** Quantidade de comandas abertas e total da mesa no mapa (D-125). */
function TableSummary({ table }: { table: DiningTable }) {
  const { t } = useTranslation()
  const count = table.openTabCount ?? 0
  if (count === 0) return null
  return (
    <span className="text-xs text-muted-foreground">
      {t('dining.table.summary', { count, total: formatMoney(table.openTotal ?? 0) })}
    </span>
  )
}
