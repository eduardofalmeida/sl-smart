import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { MoneyInput } from '@/components/ui/input'
import { cashApi, type PaymentMethod } from '@/features/pos/api/pos-api'
import { formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { diningApi, diningKeys, type DiningTable } from '../api/dining-api'
import { notifyStockWarnings } from '@/features/inventory/stock-warnings'

/**
 * Mesa com comandas abertas (D-125): lista as comandas, abre outra na mesma mesa, emite a pré-conta
 * da mesa e fecha todas com um pagamento só (o servidor gera uma venda por comanda).
 */
export function TableTabsDialog({
  table,
  onOpenChange,
  onNewTab,
}: {
  table: DiningTable | null
  onOpenChange: (open: boolean) => void
  onNewTab: (table: DiningTable) => void
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [paying, setPaying] = React.useState(false)
  const [received, setReceived] = React.useState('')
  const tableId = table?.id ?? ''
  const tabs = useQuery({
    queryKey: diningKeys.tableTabs(tableId),
    queryFn: () => diningApi.tableTabs(tableId),
    enabled: Boolean(table),
  })
  const methods = useQuery({ queryKey: ['dining', 'methods'], queryFn: cashApi.listMethods, enabled: paying })

  function refresh() {
    void queryClient.invalidateQueries({ queryKey: diningKeys.tables })
    void queryClient.invalidateQueries({ queryKey: diningKeys.tableTabs(tableId) })
  }

  function close() {
    setPaying(false)
    setReceived('')
    onOpenChange(false)
  }

  const check = useMutation({
    mutationFn: () => diningApi.checkTable(tableId),
    onSuccess: (next) => {
      toast.success(t('dining.table.checked'))
      queryClient.setQueryData(diningKeys.tableTabs(tableId), next)
      refresh()
    },
    onError: (error) => toastApiError(error),
  })
  const closeTable = useMutation({
    mutationFn: (payment: Record<string, unknown>) =>
      diningApi.closeTable(tableId, { payments: [payment] }, crypto.randomUUID()),
    onSuccess: (result) => {
      const change = Number(result.changeAmount ?? 0)
      toast.success(change > 0
        ? t('dining.table.closedWithChange', { change: formatMoney(result.changeAmount) })
        : t('dining.table.closed'))
      notifyStockWarnings(t, result.tabs.flatMap((tab) => tab.sale?.stockWarnings ?? []))
      refresh()
      close()
    },
    onError: (error) => toastApiError(error),
  })

  const data = tabs.data
  const cash = methods.data?.find((method) => method.kind === 'CASH' && method.active)

  function pay(method: PaymentMethod) {
    if (!data) return
    const amount = String(data.total)
    closeTable.mutate({
      paymentMethodId: method.id,
      amount,
      receivedAmount: method.kind === 'CASH' ? (parseDecimal(received) ?? amount) : undefined,
    })
  }

  return (
    <Dialog open={Boolean(table)} onOpenChange={(open) => { if (!open) close() }}>
      <DialogContent sheetOnCompact>
        <DialogHeader>
          <DialogTitle>{table?.name}</DialogTitle>
          <DialogDescription>{t('dining.table.description', { count: data?.tabs.length ?? table?.openTabCount ?? 0 })}</DialogDescription>
        </DialogHeader>
        {tabs.isError ? <QueryError error={tabs.error} onRetry={() => void tabs.refetch()} /> : null}
        {tabs.isPending && !tabs.isError ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {data ? (
          <ul className="grid gap-2" aria-label={t('dining.table.tabsLabel')}>
            {data.tabs.map((tab) => (
              <li key={tab.id}>
                <Link
                  to={`/comandas/${tab.id}`}
                  className="flex items-center justify-between gap-3 rounded-lg border bg-card px-3 py-2 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  <span className="min-w-0">
                    <span className="block font-medium">{tab.guestName || tab.number}</span>
                    <span className="text-xs text-muted-foreground">{tab.number}</span>
                  </span>
                  <span className="flex items-center gap-2">
                    {tab.status === 'AWAITING_PAYMENT' ? <Badge variant="info">{t('dining.table.awaiting')}</Badge> : null}
                    <span className="tabular-nums">{formatMoney(tab.total)}</span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        ) : null}
        {data ? (
          <dl className="grid gap-1 border-t pt-2 text-sm">
            {Number(data.serviceFee) > 0 ? (
              <div className="flex justify-between gap-2">
                <dt className="text-muted-foreground">{t('dining.table.serviceFee')}</dt>
                <dd className="tabular-nums">{formatMoney(data.serviceFee)}</dd>
              </div>
            ) : null}
            <div className="flex justify-between gap-2 text-base font-semibold">
              <dt>{t('dining.table.total')}</dt>
              <dd className="tabular-nums">{formatMoney(data.total)}</dd>
            </div>
          </dl>
        ) : null}
        {paying && data ? (
          <div className="grid gap-2">
            <p className="text-sm text-muted-foreground">{t('dining.table.payHint')}</p>
            {cash ? (
              <div className="grid gap-1.5">
                <Label htmlFor="table-received">{t('cash.kinds.CASH')}</Label>
                <MoneyInput
                  id="table-received"
                  value={maskDecimal(received, 2)}
                  onChange={(event) => setReceived(maskDecimal(event.target.value, 2))}
                />
              </div>
            ) : null}
            <div className="flex flex-wrap gap-2">
              {(methods.data ?? []).filter((method) => method.active).map((method) => (
                <Button key={method.id} type="button" onClick={() => pay(method)} disabled={closeTable.isPending}>
                  {method.name}
                </Button>
              ))}
            </div>
          </div>
        ) : null}
        <DialogFooter className="flex-wrap gap-2">
          {table ? (
            <Button type="button" variant="outline" onClick={() => onNewTab(table)}>{t('dining.table.newTab')}</Button>
          ) : null}
          <Button type="button" variant="outline" onClick={() => check.mutate()} disabled={!data || check.isPending}>
            {t('dining.table.check')}
          </Button>
          {paying ? null : (
            <Button type="button" onClick={() => setPaying(true)} disabled={!data || Number(data.total) <= 0}>
              {t('dining.table.close')}
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
