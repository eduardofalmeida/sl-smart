import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus, Settings2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { Alert } from '@/components/ui/alert'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { format, parseISO } from 'date-fns'
import { formatDateTime, formatMoney, formatQuantity } from '@/lib/format'
import {
  inventoryApi,
  inventoryKeys,
  MOVEMENT_FILTER_REASONS,
  TRANSFER_STATUSES,
  COUNT_STATUSES,
  type Balance,
  type Count,
  type Lot,
  type Movement,
  type Transfer,
} from '../api/inventory-api'
import { CountSheet } from '../components/count-sheet'
import { LinesDialog } from '../components/lines-dialog'
import { MovementSheet } from '../components/movement-sheet'
import { OperationStatus } from '../components/operation-status'
import { StockSettingsDialog } from '../components/stock-settings-dialog'
import { TransferSheet } from '../components/transfer-sheet'

const TABS = ['balances', 'movements', 'transfers', 'counts'] as const
type Tab = (typeof TABS)[number]
const ALL = 'ALL'

function formatDay(value?: string): string {
  if (!value) return '—'
  return format(parseISO(value), 'dd/MM/yyyy')
}

function nextExpiry(lots: Lot[]): string | undefined {
  return lots
    .map((lot) => lot.expiryDate)
    .filter((date): date is string => Boolean(date))
    .sort()[0]
}

export function StockPage() {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const canAdjust = can(PERMISSIONS.inventoryAdjust)
  const canConfigure = can(PERMISSIONS.settingsManage)
  const [settingsOpen, setSettingsOpen] = React.useState(false)
  const [tab, setTab] = React.useState<Tab>('balances')
  const [movementFocus, setMovementFocus] = React.useState<{ variantId: string; label: string } | null>(null)
  const [movementOpen, setMovementOpen] = React.useState(false)
  const [transferOpen, setTransferOpen] = React.useState(false)
  const [countOpen, setCountOpen] = React.useState(false)
  const actions =
    tab === 'balances' || tab === 'movements' ? (
      canAdjust ? (
        <Button onClick={() => setMovementOpen(true)}>
          <Plus aria-hidden="true" />
          {t('inventory.movements.new')}
        </Button>
      ) : null
    ) : tab === 'transfers' ? (
      canAdjust ? (
        <Button onClick={() => setTransferOpen(true)}>
          <Plus aria-hidden="true" />
          {t('inventory.transfers.new')}
        </Button>
      ) : null
    ) : canAdjust ? (
      <Button onClick={() => setCountOpen(true)}>
        <Plus aria-hidden="true" />
        {t('inventory.counts.new')}
      </Button>
    ) : null

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('inventory.title')}
        description={t('inventory.description')}
        actions={
          <div className="flex flex-wrap gap-2">
            {canConfigure ? (
              <Button variant="outline" onClick={() => setSettingsOpen(true)}>
                <Settings2 aria-hidden="true" />
                {t('inventory.settings.open')}
              </Button>
            ) : null}
            {actions}
          </div>
        }
      />
      <StockSettingsDialog open={settingsOpen} onOpenChange={setSettingsOpen} />
      <SegmentedControl
        label={t('inventory.tabsLabel')}
        value={tab}
        onValueChange={setTab}
        options={TABS.map((item) => ({ value: item, label: t(`inventory.tabs.${item}`) }))}
      />
      {tab === 'balances' && (
        <BalancesPanel
          onOpenMovements={(variantId, label) => {
            setMovementFocus({ variantId, label })
            setTab('movements')
          }}
        />
      )}
      {tab === 'movements' && <MovementsPanel focus={movementFocus} onClearFocus={() => setMovementFocus(null)} />}
      {tab === 'transfers' && <TransfersPanel canAdjust={canAdjust} />}
      {tab === 'counts' && <CountsPanel canAdjust={canAdjust} />}
      <MovementSheet open={movementOpen} onOpenChange={setMovementOpen} />
      <TransferSheet open={transferOpen} onOpenChange={setTransferOpen} />
      <CountSheet open={countOpen} onOpenChange={setCountOpen} />
    </div>
  )
}

function BalancesPanel({ onOpenMovements }: { onOpenMovements: (variantId: string, label: string) => void }) {
  const { t } = useTranslation()
  const [search, setSearch] = React.useState('')
  const [alertsOnly, setAlertsOnly] = React.useState(false)
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const pageParams = { page, size }
  const query = useQuery({
    queryKey: inventoryKeys.balances(search, alertsOnly, pageParams),
    queryFn: () => inventoryApi.listBalances(search, pageParams, alertsOnly),
    placeholderData: keepPreviousData,
  })
  const alerts = useQuery({ queryKey: inventoryKeys.alerts, queryFn: inventoryApi.alerts })
  const columns: ColumnDef<Balance, unknown>[] = [
    {
      header: t('inventory.product'),
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.displayName}</span>
          {row.original.code ? <span className="text-xs text-muted-foreground">{row.original.code}</span> : null}
        </div>
      ),
    },
    { header: t('inventory.available'), cell: ({ row }) => formatQuantity(row.original.available) },
    { header: t('inventory.reserved'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatQuantity(row.original.reservedQuantity) },
    { header: t('inventory.onHand'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatQuantity(row.original.quantity) },
    { header: t('catalog.products.minStock'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatQuantity(row.original.minStock) },
    { header: t('inventory.avgCost'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatMoney(row.original.avgCost) },
    { header: t('inventory.nextExpiry'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatDay(nextExpiry(row.original.lots)) },
    {
      header: t('common.status'),
      cell: ({ row }) =>
        row.original.lowStock ? <Badge variant="warning">{t('inventory.lowStock')}</Badge> : null,
    },
  ]
  const hasAlerts = Boolean(alerts.data?.lowStock.length || alerts.data?.expiringLots.length)
  return (
    <div className="flex flex-col gap-4">
      {hasAlerts ? (
        <Alert variant="warning">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <span>
              {t('inventory.alertsSummary', {
                low: alerts.data?.lowStock.length ?? 0,
                expiring: alerts.data?.expiringLots.length ?? 0,
              })}
            </span>
            <Button
              size="sm"
              variant={alertsOnly ? 'default' : 'outline'}
              onClick={() => {
                setAlertsOnly((current) => !current)
                setPage(0)
              }}
            >
              {alertsOnly ? t('inventory.showAllBalances') : t('inventory.alertsOnly')}
            </Button>
          </div>
        </Alert>
      ) : null}
      {alerts.data?.expiringLots.length ? (
        <div className="grid gap-2">
          <h2 className="text-sm font-medium">{t('inventory.expiringTitle')}</h2>
          <ul className="flex flex-wrap gap-2">
            {alerts.data.expiringLots.map((lot) => (
              <li key={lot.lotId}>
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => onOpenMovements(lot.variantId, lot.displayName)}
                >
                  {lot.displayName} · {lot.lotCode} · {formatDay(lot.expiryDate)}
                </Button>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      <FilterBar
        search={search}
        onSearchChange={(value) => {
          setSearch(value)
          setPage(0)
        }}
        searchPlaceholder={t('inventory.searchPlaceholder')}
        onClear={
          search || alertsOnly
            ? () => {
                setSearch('')
                setAlertsOnly(false)
                setPage(0)
              }
            : undefined
        }
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.variantId}
          loading={query.isPending}
          emptyTitle={t('inventory.empty')}
          getRowClassName={(row) => (row.lowStock ? 'bg-warning-surface/70' : undefined)}
          onRowClick={(row) => onOpenMovements(row.variantId, row.displayName)}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(row) => (
            <button
              type="button"
              className="flex w-full flex-col gap-1 p-4 text-left"
              onClick={() => onOpenMovements(row.variantId, row.displayName)}
            >
              <span className="font-medium">{row.displayName}</span>
              <span className="text-xs text-muted-foreground">
                {t('inventory.available')}: {formatQuantity(row.available)} · {t('inventory.reserved')}:{' '}
                {formatQuantity(row.reservedQuantity)}
              </span>
              {row.lowStock ? <Badge variant="warning">{t('inventory.lowStock')}</Badge> : null}
            </button>
          )}
        />
      )}
    </div>
  )
}

function MovementsPanel({
  focus,
  onClearFocus,
}: {
  focus: { variantId: string; label: string } | null
  onClearFocus: () => void
}) {
  const { t } = useTranslation()
  const [reason, setReason] = React.useState<string | undefined>()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const focusId = focus?.variantId
  const [seenFocus, setSeenFocus] = React.useState(focusId)
  if (focusId !== seenFocus) {
    setSeenFocus(focusId)
    setPage(0)
  }
  const filters = { variantId: focus?.variantId, reason }
  const pageParams = { page, size, sort: 'createdAt,desc' }
  const query = useQuery({
    queryKey: inventoryKeys.movements(filters, pageParams),
    queryFn: () => inventoryApi.listMovements(filters, pageParams),
    placeholderData: keepPreviousData,
  })
  const columns: ColumnDef<Movement, unknown>[] = [
    { header: t('inventory.when'), cell: ({ row }) => formatDateTime(row.original.createdAt) },
    { header: t('inventory.product'), accessorKey: 'displayName' },
    { header: t('inventory.reason'), cell: ({ row }) => t(`inventory.reasons.${row.original.reason}`) },
    {
      header: t('inventory.quantity'),
      cell: ({ row }) => (
        <span className={row.original.direction === 'OUT' ? 'text-destructive' : 'text-success'}>
          {row.original.direction === 'OUT' ? '−' : '+'}
          {formatQuantity(row.original.quantity)}
        </span>
      ),
    },
    { header: t('inventory.unitCost'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatMoney(row.original.unitCost) },
    {
      header: t('inventory.lotCode'),
      meta: { hideBelow: 'xl' },
      cell: ({ row }) =>
        [row.original.lotCode, row.original.expiryDate ? formatDay(row.original.expiryDate) : undefined]
          .filter(Boolean)
          .join(' · ') || '—',
    },
    { header: t('inventory.notes'), meta: { hideBelow: 'xl' }, cell: ({ row }) => row.original.notes || '—' },
    { header: t('inventory.balanceAfter'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatQuantity(row.original.balanceAfter) },
  ]
  if (query.isError) {
    return <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
  }
  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-2">
        <Select
          value={reason ?? ALL}
          onValueChange={(value) => {
            setReason(value === ALL ? undefined : value)
            setPage(0)
          }}
        >
          <SelectTrigger className="w-56" aria-label={t('inventory.reason')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('inventory.movements.allReasons')}</SelectItem>
            {MOVEMENT_FILTER_REASONS.map((item) => (
              <SelectItem key={item} value={item}>
                {t(`inventory.reasons.${item}`)}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        {focus ? (
          <Button variant="outline" size="sm" onClick={onClearFocus}>
            {t('inventory.movements.filteredBy', { name: focus.label })} · {t('inventory.movements.clearProduct')}
          </Button>
        ) : null}
      </div>
      <DataTable
        columns={columns}
        data={query.data?.content ?? []}
        getRowId={(row) => row.id}
        loading={query.isPending}
        emptyTitle={t('inventory.movements.empty')}
        renderMobileCard={(movement) => (
          <RecordCard title={movement.displayName}>
            <span>{t(`inventory.reasons.${movement.reason}`)}</span>
            <span>
              {movement.direction === 'OUT' ? '−' : '+'}
              {formatQuantity(movement.quantity)}
            </span>
            <span>{formatDateTime(movement.createdAt)}</span>
          </RecordCard>
        )}
        pagination={{
          page,
          pageSize: size,
          totalElements: query.data?.totalElements ?? 0,
          onPageChange: setPage,
          onPageSizeChange: (next) => {
            setSize(next)
            setPage(0)
          },
        }}
      />
    </div>
  )
}

function TransfersPanel({ canAdjust }: { canAdjust: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [status, setStatus] = React.useState<string | undefined>()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [receiving, setReceiving] = React.useState<Transfer | null>(null)
  const [cancelling, setCancelling] = React.useState<Transfer | null>(null)
  const [detail, setDetail] = React.useState<Transfer | null>(null)
  const pageParams = { page, size, sort: 'createdAt,desc' }
  const query = useQuery({
    queryKey: inventoryKeys.transfers(status, pageParams),
    queryFn: () => inventoryApi.listTransfers(status, pageParams),
    placeholderData: keepPreviousData,
  })
  const columns: ColumnDef<Transfer, unknown>[] = [
    { header: t('inventory.number'), accessorKey: 'number' },
    { header: t('inventory.transfers.destination'), accessorKey: 'destinationStoreName' },
    {
      header: t('inventory.items'),
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => row.original.items.length,
    },
    {
      header: t('common.status'),
      cell: ({ row }) => (
        <OperationStatus status={row.original.status} label={t(`inventory.transferStatuses.${row.original.status}`)} />
      ),
    },
    { header: t('inventory.when'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatDateTime(row.original.createdAt) },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) =>
        canAdjust && row.original.status === 'IN_TRANSIT' ? (
          <div className="flex justify-end gap-2">
            <Button
              size="sm"
              variant="outline"
              onClick={(event) => {
                event.stopPropagation()
                setReceiving(row.original)
              }}
            >
              {t('inventory.transfers.receive')}
            </Button>
            <Button
              size="sm"
              variant="ghost"
              onClick={(event) => {
                event.stopPropagation()
                setCancelling(row.original)
              }}
            >
              {t('common.cancel')}
            </Button>
          </div>
        ) : null,
    },
  ]
  return (
    <>
      <Select
        value={status ?? ALL}
        onValueChange={(value) => {
          setStatus(value === ALL ? undefined : value)
          setPage(0)
        }}
      >
        <SelectTrigger className="w-48" aria-label={t('common.status')}>
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value={ALL}>{t('inventory.purchases.allStatuses')}</SelectItem>
          {TRANSFER_STATUSES.map((item) => (
            <SelectItem key={item} value={item}>
              {t(`inventory.transferStatuses.${item}`)}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('inventory.transfers.empty')}
          onRowClick={setDetail}
          renderMobileCard={(transfer) => (
            <RecordCard
              title={transfer.number}
              action={
                canAdjust && transfer.status === 'IN_TRANSIT' ? (
                  <div className="flex flex-col gap-2">
                    <Button size="sm" variant="outline" onClick={(event) => { event.stopPropagation(); setReceiving(transfer) }}>{t('inventory.transfers.receive')}</Button>
                    <Button size="sm" variant="ghost" onClick={(event) => { event.stopPropagation(); setCancelling(transfer) }}>{t('common.cancel')}</Button>
                  </div>
                ) : null
              }
            >
              <span>{transfer.destinationStoreName}</span>
              <OperationStatus status={transfer.status} label={t(`inventory.transferStatuses.${transfer.status}`)} />
            </RecordCard>
          )}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
        />
      )}
      <LinesDialog
        open={detail !== null}
        onOpenChange={(open) => !open && setDetail(null)}
        title={detail?.number ?? ''}
        description={detail ? t(`inventory.transferStatuses.${detail.status}`) : undefined}
        lines={(detail?.items ?? []).map((item) => ({
          id: item.id,
          title: item.displayName || item.variantId,
          detail: formatQuantity(item.quantity),
        }))}
      />
      <ConfirmDialog
        open={!!receiving}
        onOpenChange={(open) => !open && setReceiving(null)}
        title={t('inventory.transfers.receiveTitle')}
        description={t('inventory.transfers.receiveDescription', { number: receiving?.number })}
        onConfirm={async () => {
          if (!receiving) return
          await inventoryApi.receiveTransfer(receiving.id)
          await queryClient.invalidateQueries({ queryKey: ['stock'] })
          toast.success(t('inventory.transfers.received'))
        }}
      />
      <ConfirmDialog
        open={!!cancelling}
        onOpenChange={(open) => !open && setCancelling(null)}
        title={t('inventory.transfers.cancelTitle')}
        description={t('inventory.transfers.cancelDescription', { number: cancelling?.number })}
        destructive
        onConfirm={async () => {
          if (!cancelling) return
          await inventoryApi.cancelTransfer(cancelling.id)
          await queryClient.invalidateQueries({ queryKey: ['stock'] })
          toast.success(t('inventory.transfers.cancelled'))
        }}
      />
    </>
  )
}

function CountsPanel({ canAdjust }: { canAdjust: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [status, setStatus] = React.useState<string | undefined>()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [applying, setApplying] = React.useState<Count | null>(null)
  const [cancelling, setCancelling] = React.useState<Count | null>(null)
  const [detail, setDetail] = React.useState<Count | null>(null)
  const pageParams = { page, size, sort: 'createdAt,desc' }
  const query = useQuery({
    queryKey: inventoryKeys.counts(status, pageParams),
    queryFn: () => inventoryApi.listCounts(status, pageParams),
    placeholderData: keepPreviousData,
  })
  const columns: ColumnDef<Count, unknown>[] = [
    { header: t('inventory.number'), accessorKey: 'number' },
    { header: t('inventory.items'), meta: { hideBelow: 'lg' }, cell: ({ row }) => row.original.items.length },
    {
      header: t('common.status'),
      cell: ({ row }) => (
        <OperationStatus status={row.original.status} label={t(`inventory.countStatuses.${row.original.status}`)} />
      ),
    },
    { header: t('inventory.when'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatDateTime(row.original.createdAt) },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) =>
        canAdjust && row.original.status === 'DRAFT' ? (
          <div className="flex justify-end gap-2">
            <Button
              size="sm"
              onClick={(event) => {
                event.stopPropagation()
                setApplying(row.original)
              }}
            >
              {t('inventory.counts.apply')}
            </Button>
            <Button
              size="sm"
              variant="ghost"
              onClick={(event) => {
                event.stopPropagation()
                setCancelling(row.original)
              }}
            >
              {t('common.cancel')}
            </Button>
          </div>
        ) : null,
    },
  ]
  return (
    <>
      <Select
        value={status ?? ALL}
        onValueChange={(value) => {
          setStatus(value === ALL ? undefined : value)
          setPage(0)
        }}
      >
        <SelectTrigger className="w-48" aria-label={t('common.status')}>
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value={ALL}>{t('inventory.purchases.allStatuses')}</SelectItem>
          {COUNT_STATUSES.map((item) => (
            <SelectItem key={item} value={item}>
              {t(`inventory.countStatuses.${item}`)}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('inventory.counts.empty')}
          renderMobileCard={(count) => (
            <RecordCard
              title={count.number}
              action={
                canAdjust && count.status === 'DRAFT' ? (
                  <div className="flex flex-col gap-2">
                    <Button size="sm" onClick={(event) => { event.stopPropagation(); setApplying(count) }}>{t('inventory.counts.apply')}</Button>
                    <Button size="sm" variant="ghost" onClick={(event) => { event.stopPropagation(); setCancelling(count) }}>{t('common.cancel')}</Button>
                  </div>
                ) : null
              }
            >
              <span>{t('inventory.items')}: {count.items.length}</span>
              <OperationStatus status={count.status} label={t(`inventory.countStatuses.${count.status}`)} />
            </RecordCard>
          )}
          onRowClick={setDetail}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
        />
      )}
      <LinesDialog
        open={detail !== null}
        onOpenChange={(open) => !open && setDetail(null)}
        title={detail?.number ?? ''}
        description={detail ? t(`inventory.countStatuses.${detail.status}`) : undefined}
        lines={(detail?.items ?? []).map((item) => ({
          id: item.id,
          title: item.displayName || item.variantId,
          detail: `${t('inventory.counts.counted')}: ${formatQuantity(item.countedQuantity)} · ${formatQuantity(item.expectedQuantity)}`,
        }))}
      />
      <ConfirmDialog
        open={!!applying}
        onOpenChange={(open) => !open && setApplying(null)}
        title={t('inventory.counts.applyTitle')}
        description={t('inventory.counts.applyDescription', { number: applying?.number })}
        onConfirm={async () => {
          if (!applying) return
          await inventoryApi.applyCount(applying.id)
          await queryClient.invalidateQueries({ queryKey: ['stock'] })
          toast.success(t('inventory.counts.applied'))
        }}
      />
      <ConfirmDialog
        open={!!cancelling}
        onOpenChange={(open) => !open && setCancelling(null)}
        title={t('inventory.counts.cancelTitle')}
        description={t('inventory.counts.cancelDescription', { number: cancelling?.number })}
        destructive
        onConfirm={async () => {
          if (!cancelling) return
          await inventoryApi.cancelCount(cancelling.id)
          await queryClient.invalidateQueries({ queryKey: ['stock'] })
          toast.success(t('inventory.counts.cancelled'))
        }}
      />
    </>
  )
}
