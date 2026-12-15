import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/feedback/empty-state'
import { QueryError } from '@/components/feedback/query-error'
import { SectionHeading } from '@/components/layout/section-heading'
import { PageHeader } from '@/components/layout/page-header'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Stat } from '@/components/ui/stat'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { SetupChecklistCard } from '@/features/home/components/setup-checklist-card'
import { formatMoney } from '@/lib/format'
import { localDay, orderedRange, shiftDay, todayRange, toInstant, type DayRange } from '@/lib/period'
import { useMediaQuery } from '@/lib/use-media-query'
import { reportsApi, reportsKeys, type Dashboard, type HourAmount, type NamedAmount } from '../api/reports-api'

export function DashboardPage() {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const initial = React.useMemo(() => todayRange(), [])
  const [from, setFrom] = React.useState(initial.from)
  const [to, setTo] = React.useState(initial.to)
  const [allStores, setAllStores] = React.useState(false)
  const { from: start, to: end } = orderedRange(from, to)
  const query = useQuery({
    queryKey: reportsKeys.dashboard(toInstant(start, false), toInstant(end, true), allStores),
    queryFn: () => reportsApi.dashboard(toInstant(start, false), toInstant(end, true), allStores),
  })

  const presets: Array<{ id: string; label: string; range: DayRange }> = [
    { id: 'today', label: t('dashboard.today'), range: todayRange() },
    { id: 'week', label: t('dashboard.days7'), range: { from: shiftDay(initial.from, -6), to: initial.to } },
    { id: 'month30', label: t('dashboard.days30'), range: { from: shiftDay(initial.from, -29), to: initial.to } },
    {
      id: 'month',
      label: t('dashboard.thisMonth'),
      range: { from: localDay(new Date(new Date().getFullYear(), new Date().getMonth(), 1)), to: initial.to },
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('dashboard.title')}
        description={t('dashboard.description')}
        actions={
          <Button variant="outline" asChild>
            <Link to="/relatorios">{t('dashboard.openReports')}</Link>
          </Button>
        }
      />
      <SetupChecklistCard />
      <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
        <SegmentedControl
          label={t('dashboard.period')}
          value={presets.find((preset) => preset.range.from === from && preset.range.to === to)?.id ?? 'custom'}
          onValueChange={(id) => {
            const preset = presets.find((item) => item.id === id)
            if (!preset) return
            setFrom(preset.range.from)
            setTo(preset.range.to)
          }}
          options={presets.map((preset) => ({ value: preset.id, label: preset.label }))}
        />
        <div className="grid gap-3 sm:grid-cols-[10rem_10rem_auto] sm:items-end">
          <div className="grid gap-2">
            <Label htmlFor="dash-from">{t('dashboard.from')}</Label>
            <Input id="dash-from" type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="dash-to">{t('dashboard.to')}</Label>
            <Input id="dash-to" type="date" value={to} onChange={(event) => setTo(event.target.value)} />
          </div>
          <label className="flex h-10 items-center gap-2 text-sm">
            <Checkbox id="dash-all" checked={allStores} onCheckedChange={(value) => setAllStores(value === true)} />
            {t('dashboard.allStores')}
          </label>
        </div>
      </div>

      {query.isPending ? (
        <div className="grid gap-3 sm:grid-cols-3" aria-busy="true">
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : null}
      {query.isError ? <QueryError error={query.error} onRetry={() => query.refetch()} /> : null}

      {query.data ? (
        <DashboardBody
          data={query.data}
          canOpenStock={can(PERMISSIONS.inventoryView)}
          canOpenFinance={can(PERMISSIONS.financeView)}
        />
      ) : null}
    </div>
  )
}

function DashboardBody({ data, canOpenStock, canOpenFinance }: { data: Dashboard; canOpenStock: boolean; canOpenFinance: boolean }) {
  const { t } = useTranslation()
  const phone = useMediaQuery('(max-width: 767px)')
  const stockouts = data.stock.stockouts
  const lowStock = data.stock.lowStock
  const losses = moneyIsPositive(data.stock.losses)
  const stockNeedsAction = stockouts > 0 || lowStock > 0 || losses

  return (
    <div className="grid gap-8">
      <section className="grid gap-3" aria-labelledby="dash-period">
        <SectionHeading id="dash-period" title={t('dashboard.periodResult')} description={t('dashboard.periodHint')} />
        <div className="grid gap-3 sm:grid-cols-3">
          <Stat label={t('dashboard.revenue')} value={formatMoney(data.sales.revenue)} emphasis />
          <Stat label={t('dashboard.salesCount')} value={String(data.sales.count)} />
          <Stat label={t('dashboard.averageTicket')} value={formatMoney(data.sales.averageTicket)} />
        </div>
      </section>

      <section className="grid gap-3" aria-labelledby="dash-composition">
        <SectionHeading id="dash-composition" title={t('dashboard.composition')} description={t('dashboard.compositionHint')} />
        <div className="grid gap-6 xl:grid-cols-2">
          <div className="grid content-start gap-6">
            <BreakdownCard
              title={t('dashboard.byHour')}
              description={t('dashboard.hourHint')}
              empty={t('dashboard.emptyPeriod')}
              rows={hoursAsRows(data.sales.byHour)}
              labelOf={(name) => `${name}h`}
              countLabel={(count) => t('dashboard.countSales', { count })}
              band={phone}
            />
            <BreakdownCard
              title={t('dashboard.byChannel')}
              empty={t('dashboard.emptyPeriod')}
              rows={data.sales.byChannel}
              labelOf={(name) => named(t, `dashboard.channels.${name}`, name)}
              countLabel={(count) => t('dashboard.countSales', { count })}
            />
          </div>
          <RankingCard
            title={t('dashboard.topProducts')}
            description={t('dashboard.topProductsHint')}
            empty={t('dashboard.emptyProducts')}
            rows={data.topProducts}
            countLabel={(count) => t('dashboard.countLines', { count })}
          />
        </div>
      </section>

      <BreakdownCard
        title={t('dashboard.byPayment')}
        description={t('dashboard.paymentHint')}
        empty={t('dashboard.emptyPayments')}
        rows={data.sales.byPayment}
        labelOf={(name) => named(t, `cash.kinds.${name}`, name)}
        countLabel={(count) => t('dashboard.countPayments', { count })}
      />

      <section className="grid gap-3" aria-labelledby="dash-stock">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <SectionHeading id="dash-stock" title={t('dashboard.stockTitle')} description={t('dashboard.stockHint')} />
          <Stat label={t('dashboard.inventory')} value={formatMoney(data.stock.inventoryValue)} />
        </div>
        {stockNeedsAction ? (
          <Alert variant={stockouts > 0 ? 'destructive' : 'warning'} title={t('dashboard.stockAlert')}>
            <ul className="grid gap-1">
              {stockouts > 0 ? <li>{t('dashboard.stockoutsCount', { count: stockouts })}</li> : null}
              {lowStock > 0 ? <li>{t('dashboard.lowStockCount', { count: lowStock })}</li> : null}
              {losses ? <li>{t('dashboard.lossesAmount', { amount: formatMoney(data.stock.losses) })}</li> : null}
            </ul>
            {canOpenStock ? (
              <Button variant="link" className="h-auto justify-start px-0" asChild>
                <Link to="/estoque">{t('dashboard.openStock')}</Link>
              </Button>
            ) : null}
          </Alert>
        ) : (
          <p className="text-sm text-muted-foreground">{t('dashboard.stockClear')}</p>
        )}
      </section>

      <section className="grid gap-3" aria-labelledby="dash-now">
        <SectionHeading id="dash-now" title={t('dashboard.now')} description={t('dashboard.nowHint')} />
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <Stat label={t('dashboard.occupiedTables')} value={String(data.operations.occupiedTables)} />
          <Stat label={t('dashboard.openTabs')} value={String(data.operations.openTabs)} />
          <Stat label={t('dashboard.openDeliveries')} value={String(data.operations.openDeliveries)} />
          <Stat label={t('dashboard.openCash')} value={String(data.operations.openCashSessions)} />
        </div>
      </section>

      <section className="grid gap-3" aria-labelledby="dash-finance">
        <SectionHeading id="dash-finance" title={t('dashboard.position')} description={t('dashboard.positionHint')} />
        <div className="grid gap-3 sm:grid-cols-3">
          <Stat label={t('dashboard.openReceivables')} value={formatMoney(data.finance.openReceivables)} />
          <Stat label={t('dashboard.openPayables')} value={formatMoney(data.finance.openPayables)} />
          <Stat label={t('dashboard.projected')} value={formatMoney(data.finance.projectedBalance)} />
        </div>
        {canOpenFinance ? (
          <Button variant="link" className="h-auto justify-start px-0" asChild>
            <Link to="/financeiro">{t('dashboard.openFinance')}</Link>
          </Button>
        ) : null}
      </section>

      <section className="grid gap-3" aria-labelledby="dash-team">
        <SectionHeading id="dash-team" title={t('dashboard.team')} description={t('dashboard.teamHint')} />
        {data.team.length === 0 ? (
          <EmptyState title={t('dashboard.emptyTeam')} className="py-8" />
        ) : phone ? (
            <ul className="grid gap-2">
              {data.team.map((row) => (
                <li key={row.operatorId} className="grid gap-1 rounded-lg border p-3 text-sm">
                  <span className="font-medium">{row.operatorName || '—'}</span>
                  <span className="tabular-nums">{t('dashboard.teamRevenue')}: {formatMoney(row.sales)}</span>
                  <span className="text-muted-foreground">{t('dashboard.cancellations')}: {row.cancellations}</span>
                  <span className="text-muted-foreground">{t('dashboard.discounts')}: {formatMoney(row.discounts)}</span>
                </li>
              ))}
            </ul>
          ) : (
            <div className="overflow-hidden rounded-lg border bg-card">
            <Table>
              <caption className="sr-only">{t('dashboard.team')}</caption>
              <TableHeader>
                <TableRow>
                  <TableHead>{t('dashboard.operator')}</TableHead>
                  <TableHead>{t('dashboard.teamRevenue')}</TableHead>
                  <TableHead>{t('dashboard.cancellations')}</TableHead>
                  <TableHead>{t('dashboard.discounts')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {data.team.map((row) => (
                  <TableRow key={row.operatorId}>
                    <TableCell className="font-medium">{row.operatorName || '—'}</TableCell>
                    <TableCell className="tabular-nums">{formatMoney(row.sales)}</TableCell>
                    <TableCell className="tabular-nums">{row.cancellations}</TableCell>
                    <TableCell className="tabular-nums">{formatMoney(row.discounts)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            </div>
          )}
      </section>
    </div>
  )
}

function moneyIsPositive(value: string | number | null | undefined) {
  if (typeof value === 'number') return Number.isFinite(value) && value > 0
  if (typeof value !== 'string') return false
  const trimmed = value.trim()
  if (!trimmed || trimmed.startsWith('-')) return false
  const [whole = '0', fraction = ''] = trimmed.split('.')
  return Number(whole) > 0 || /[1-9]/.test(fraction)
}

function named(t: (key: string) => string, key: string, fallback: string) {
  const label = t(key)
  return label === key ? fallback : label
}

function hoursAsRows(hours: HourAmount[]): NamedAmount[] {
  return [...hours]
    .sort((left, right) => left.hour - right.hour)
    .map((hour) => ({ name: String(hour.hour).padStart(2, '0'), amount: hour.amount, count: hour.count }))
}

function BreakdownCard({
  title,
  description,
  empty,
  rows,
  labelOf,
  countLabel,
  band = false,
}: {
  title: string
  description?: string
  empty: string
  rows: NamedAmount[]
  labelOf: (name: string) => string
  countLabel: (count: number) => string
  band?: boolean
}) {
  const max = rows.reduce((peak, row) => Math.max(peak, Number(row.amount)), 0)
  return (
    <section className="grid content-start gap-3">
      <SectionHeading as="h3" title={title} description={description} />
      {rows.length === 0 ? (
        <p className="text-sm text-muted-foreground">{empty}</p>
      ) : band ? (
          <div className="flex h-28 items-end gap-1" role="img" aria-label={title}>
            {rows.map((row) => {
              const height = max > 0 ? Math.max(8, Math.round((Number(row.amount) / max) * 100)) : 0
              return (
                <div key={row.name} className="flex h-full min-w-0 flex-1 items-end" title={`${labelOf(row.name)} ${formatMoney(row.amount)}`}>
                  <span className="sr-only">{labelOf(row.name)} {formatMoney(row.amount)}</span>
                  <div className="w-full rounded-sm bg-primary" style={{ height: `${height}%` }} />
                </div>
              )
            })}
          </div>
        ) : (
          <ul className="grid gap-3">
            {rows.map((row) => {
              const width = max > 0 ? Math.max(4, Math.round((Number(row.amount) / max) * 100)) : 0
              return (
                <li key={row.name} className="grid gap-1">
                  <div className="flex flex-col gap-0.5 text-sm sm:flex-row sm:items-baseline sm:justify-between sm:gap-3">
                    <span className="min-w-0">{labelOf(row.name)}</span>
                    <span className="shrink-0 tabular-nums text-muted-foreground">
                      {formatMoney(row.amount)} · <span>{countLabel(row.count)}</span>
                    </span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-muted" aria-hidden="true">
                    <div className="h-full rounded-full bg-primary" style={{ width: `${width}%` }} />
                  </div>
                </li>
              )
            })}
          </ul>
        )}
    </section>
  )
}

function RankingCard({
  title,
  description,
  empty,
  rows,
  countLabel,
}: {
  title: string
  description: string
  empty: string
  rows: NamedAmount[]
  countLabel: (count: number) => string
}) {
  return (
    <section className="grid content-start gap-3">
      <SectionHeading as="h3" title={title} description={description} />
      {rows.length === 0 ? (
        <p className="text-sm text-muted-foreground">{empty}</p>
      ) : (
        <ol className="grid gap-2">
            {rows.map((row, index) => (
              <li key={row.name} className="flex flex-col gap-1 rounded-lg border px-3 py-2 text-sm sm:flex-row sm:items-center sm:justify-between sm:gap-3">
                <span className="min-w-0">
                  <span className="mr-2 tabular-nums text-muted-foreground">{index + 1}</span>
                  {row.name}
                </span>
                <span className="shrink-0 tabular-nums">
                  {formatMoney(row.amount)} · <span>{countLabel(row.count)}</span>
                </span>
              </li>
            ))}
          </ol>
        )}
    </section>
  )
}
