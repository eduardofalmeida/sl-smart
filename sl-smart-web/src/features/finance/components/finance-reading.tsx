import { useTranslation } from 'react-i18next'
import { EmptyState } from '@/components/feedback/empty-state'
import { SectionHeading } from '@/components/layout/section-heading'
import { Stat } from '@/components/ui/stat'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDateTime, formatMoney } from '@/lib/format'
import type { CashFlow, Dre, FinanceReading } from '../api/finance-api'
import { moneyCents, subtractMoney } from '../money'

export function FinanceReadingPanel({
  data,
  previousDre,
  previousFlow,
}: {
  data: FinanceReading
  previousDre?: Dre
  previousFlow?: CashFlow
}) {
  const { t } = useTranslation()
  const operatingExpenses = subtractMoney(data.dre.expenses, data.dre.commissions)
  const lines = [
    { label: t('finance.revenue'), hint: t('finance.revenueHint'), amount: data.dre.revenue },
    ...(Number(data.dre.serviceFees ?? 0) > 0
      ? [{ label: t('finance.serviceFees'), hint: t('finance.serviceFeesHint'), amount: data.dre.serviceFees ?? '0' }]
      : []),
    { label: t('finance.cogs'), hint: t('finance.cogsHint'), amount: data.dre.cogs },
    { label: t('finance.expenses'), hint: t('finance.expensesHint'), amount: operatingExpenses },
    { label: t('finance.commissionsSettled'), hint: t('finance.commissionsSettled'), amount: data.dre.commissions },
    { label: t('finance.profit'), hint: t('finance.profitHint'), amount: data.dre.profit, emphasis: true },
  ]
  const flowLines = [
    { label: t('finance.saleInflows'), amount: data.flow.saleInflows },
    { label: t('finance.receivableInflows'), amount: data.flow.receivableInflows },
    { label: t('finance.payableOutflows'), amount: data.flow.payableOutflows },
    { label: t('finance.commissionOutflows'), amount: data.flow.commissionOutflows },
  ]

  return (
    <div className="grid gap-8">
      <section className="grid gap-3" aria-labelledby="finance-now">
        <SectionHeading id="finance-now" title={t('finance.now')} description={t('finance.nowHint')} />
        <div className="grid gap-3 sm:grid-cols-3">
          <Stat
            label={t('finance.openReceivables')}
            value={formatMoney(data.position.openReceivables)}
            detail={t('finance.overdueReceivables', { amount: formatMoney(data.position.overdueReceivables) })}
          />
          <Stat
            label={t('finance.openPayables')}
            value={formatMoney(data.position.openPayables)}
            detail={t('finance.overduePayables', { amount: formatMoney(data.position.overduePayables) })}
          />
          <Stat label={t('finance.net')} value={formatMoney(data.flow.net)} detail={t('finance.netHint')} emphasis />
        </div>
        <div className="grid gap-6 lg:grid-cols-2">
          <Aging title={t('finance.agingReceivables')} buckets={data.position.receivableAging} />
          <Aging title={t('finance.agingPayables')} buckets={data.position.payableAging} />
        </div>
        {data.openReceivablesByCustomer.length > 0 ? (
          <div className="grid gap-2">
            <SectionHeading as="h3" title={t('finance.byCustomer')} description={t('finance.byCustomerHint')} />
            <ul className="grid gap-1">
              {data.openReceivablesByCustomer.map((row) => (
                <li key={row.id} className="flex flex-col gap-0.5 text-sm sm:flex-row sm:items-baseline sm:justify-between sm:gap-3">
                  <span className="min-w-0">{row.name || '—'}</span>
                  <span className="shrink-0 tabular-nums">{formatMoney(row.amount)}</span>
                </li>
              ))}
            </ul>
          </div>
        ) : null}
      </section>

      <section className="grid gap-6 lg:grid-cols-2" aria-labelledby="finance-result">
        <div className="grid gap-3">
          <SectionHeading id="finance-result" title={t('finance.dre')} />
          <ul className="grid gap-3">
            {lines.map((line) => (
              <li key={line.label} className="grid gap-1 border-b pb-3 last:border-b-0">
                <div className="flex items-baseline justify-between gap-3">
                  <span className={line.emphasis ? 'font-semibold' : undefined}>{line.label}</span>
                  <span className="tabular-nums font-semibold">{formatMoney(line.amount)}</span>
                </div>
                <div className="flex justify-between gap-3 text-sm text-muted-foreground">
                  <span>{line.hint}</span>
                  <span className="tabular-nums">{share(line.amount, data.dre.revenue)}</span>
                </div>
              </li>
            ))}
          </ul>
          {data.settledByCategory.length > 0 ? (
            <div className="grid gap-2">
              <SectionHeading as="h3" title={t('finance.byCategory')} />
              <ul className="grid gap-1">
                {data.settledByCategory.map((row) => (
                  <li key={`${row.kind}-${row.name}`} className="flex items-baseline justify-between gap-3 text-sm">
                    <span>
                      {row.name}
                      <span className="text-muted-foreground"> · {categoryKind(t, String(row.kind))}</span>
                    </span>
                    <span className="tabular-nums">{formatMoney(row.amount)}</span>
                  </li>
                ))}
              </ul>
            </div>
          ) : null}
        </div>
        <div className="grid content-start gap-3">
          <SectionHeading title={t('finance.cashFlow')} description={t('finance.flowParts')} />
          <ul className="grid gap-2">
            {flowLines.map((line) => (
              <li key={line.label} className="flex items-baseline justify-between gap-3 text-sm">
                <span>{line.label}</span>
                <span className="tabular-nums">{formatMoney(line.amount)}</span>
              </li>
            ))}
            <li className="flex items-baseline justify-between gap-3 border-t pt-2 font-semibold">
              <span>{t('finance.net')}</span>
              <span className="tabular-nums">{formatMoney(data.flow.net)}</span>
            </li>
          </ul>
          <SectionHeading as="h3" title={t('finance.movements')} />
          {data.movementsTruncated ? <p className="text-sm text-muted-foreground">{t('finance.movementsTruncated')}</p> : null}
          {data.movements.length === 0 ? (
            <EmptyState title={t('finance.emptyMovements')} className="py-8" />
          ) : (
            <div className="overflow-hidden rounded-lg border bg-card">
            <Table>
              <caption className="sr-only">{t('finance.movements')}</caption>
              <TableHeader>
                <TableRow>
                  <TableHead>{t('finance.dueDate')}</TableHead>
                  <TableHead>{t('finance.origin')}</TableHead>
                  <TableHead>{t('finance.accountDescription')}</TableHead>
                  <TableHead className="text-right">{t('finance.amount')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {data.movements.map((row, index) => (
                  <TableRow key={`${row.occurredAt}-${row.source}-${index}`}>
                    <TableCell>{formatDateTime(row.occurredAt)}</TableCell>
                    <TableCell>{sourceLabel(t, row.source)}</TableCell>
                    <TableCell>{row.description}</TableCell>
                    <TableCell className="text-right tabular-nums">
                      {row.direction === 'OUT' ? '− ' : ''}
                      {formatMoney(row.amount)}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            </div>
          )}
        </div>
      </section>

      {previousDre && previousFlow ? (
        <section className="grid gap-3" aria-labelledby="finance-compare">
          <SectionHeading id="finance-compare" title={t('finance.comparison')} description={t('finance.comparisonHint')} />
          <div className="overflow-hidden rounded-lg border bg-card">
          <Table>
            <caption className="sr-only">{t('finance.comparison')}</caption>
            <TableHeader>
              <TableRow>
                <TableHead>{t('finance.accountDescription')}</TableHead>
                <TableHead className="text-right">{t('dashboard.period')}</TableHead>
                <TableHead className="hidden text-right sm:table-cell">{t('finance.previous')}</TableHead>
                <TableHead className="hidden text-right md:table-cell">{t('finance.delta')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              <CompareRow label={t('finance.revenue')} current={data.dre.revenue} previous={previousDre.revenue} />
              <CompareRow label={t('finance.profit')} current={data.dre.profit} previous={previousDre.profit} />
              <CompareRow label={t('finance.net')} current={data.flow.net} previous={previousFlow.net} />
            </TableBody>
          </Table>
          </div>
        </section>
      ) : null}
    </div>
  )
}

function Aging({ title, buckets }: { title: string; buckets: FinanceReading['position']['receivableAging'] }) {
  const { t } = useTranslation()
  return (
    <div className="grid gap-2">
      <SectionHeading as="h3" title={title} />
      <ul className="grid gap-1">
        {buckets.map((bucket) => (
          <li key={bucket.key} className="flex flex-col gap-0.5 text-sm sm:flex-row sm:items-baseline sm:justify-between sm:gap-3">
            <span className="min-w-0">{t(`finance.buckets.${bucket.key}`)}</span>
            <span className="tabular-nums">
              {formatMoney(bucket.amount)}
              <span className="text-muted-foreground"> · {bucket.count}</span>
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function CompareRow({ label, current, previous }: { label: string; current: string; previous: string }) {
  const delta = moneyCents(current) - moneyCents(previous)
  const sign = delta > 0 ? '+' : ''
  return (
    <TableRow>
      <TableCell>{label}</TableCell>
      <TableCell className="text-right tabular-nums">{formatMoney(current)}</TableCell>
      <TableCell className="hidden text-right tabular-nums sm:table-cell">{formatMoney(previous)}</TableCell>
      <TableCell className="hidden text-right tabular-nums md:table-cell">{sign}{formatMoney(delta / 100)}</TableCell>
    </TableRow>
  )
}

function categoryKind(t: (key: 'finance.categoryKinds.INCOME' | 'finance.categoryKinds.COGS' | 'finance.categoryKinds.EXPENSE') => string, kind: string) {
  if (kind === 'INCOME' || kind === 'COGS' || kind === 'EXPENSE') return t(`finance.categoryKinds.${kind}`)
  return kind
}

function sourceLabel(t: (key: 'finance.sources.SALE_PAYMENT' | 'finance.sources.RECEIVABLE' | 'finance.sources.PAYABLE' | 'finance.sources.COMMISSION') => string, source: string) {
  if (source === 'SALE_PAYMENT' || source === 'RECEIVABLE' || source === 'PAYABLE' || source === 'COMMISSION') {
    return t(`finance.sources.${source}`)
  }
  return source
}

function share(amount: string, revenue: string) {
  const total = moneyCents(revenue)
  if (total === 0) return '—'
  const pct = (moneyCents(amount) / total) * 100
  return `${pct.toFixed(1).replace('.', ',')}%`
}
