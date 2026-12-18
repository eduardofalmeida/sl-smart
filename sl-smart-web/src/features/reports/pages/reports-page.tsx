import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { EmptyState } from '@/components/feedback/empty-state'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatMoney } from '@/lib/format'
import { useMediaQuery } from '@/lib/use-media-query'
import { localDay, monthToDateRange, orderedRange, shiftDay, todayRange, toInstant, type DayRange } from '@/lib/period'
import { reportsApi, reportsKeys, type ReportKind } from '../api/reports-api'

const KINDS: ReportKind[] = [
  'SALES',
  'PRODUCTS',
  'MARGIN',
  'ABC',
  'STOCK',
  'CASH',
  'FINANCE',
  'DELIVERY',
  'COMMISSIONS',
  'SERVICE_FEES',
  'AUDIT',
]

export function ReportsPage() {
  const { t } = useTranslation()
  const initial = React.useMemo(() => monthToDateRange(), [])
  const [kind, setKind] = React.useState<ReportKind>('SALES')
  const [from, setFrom] = React.useState(initial.from)
  const [to, setTo] = React.useState(initial.to)
  const [allStores, setAllStores] = React.useState(false)
  const wide = useMediaQuery('(min-width: 768px)')
  const [exporting, setExporting] = React.useState<'csv' | 'xlsx' | 'pdf' | null>(null)
  const range = orderedRange(from, to)
  const start = toInstant(range.from, false)
  const end = toInstant(range.to, true)
  const query = useQuery({
    queryKey: reportsKeys.table(kind, start, end, allStores),
    queryFn: () => reportsApi.table(kind, start, end, allStores),
  })

  async function download(format: 'csv' | 'xlsx' | 'pdf') {
    setExporting(format)
    try {
      await reportsApi.export(kind, start, end, allStores, format)
      toast.success(t('reports.exported'))
    } catch (error) {
      toastApiError(error)
    } finally {
      setExporting(null)
    }
  }

  const presets: Array<{ id: string; label: string; range: DayRange }> = [
    { id: 'today', label: t('dashboard.today'), range: todayRange() },
    { id: 'week', label: t('dashboard.days7'), range: { from: shiftDay(initial.to, -6), to: initial.to } },
    { id: 'month', label: t('dashboard.thisMonth'), range: initial },
    {
      id: 'previous',
      label: t('finance.previous'),
      range: {
        from: localDay(new Date(new Date().getFullYear(), new Date().getMonth() - 1, 1)),
        to: localDay(new Date(new Date().getFullYear(), new Date().getMonth(), 0)),
      },
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('reports.title')} description={t('reports.description')} />
      {wide ? (
        <SegmentedControl
          scroll
          label={t('reports.title')}
          value={kind}
          onValueChange={setKind}
          options={KINDS.map((item) => ({ value: item, label: t(`reports.kinds.${item}`) }))}
        />
      ) : (
        <NativeSelect aria-label={t('reports.title')} value={kind} onChange={(event) => setKind(event.target.value as ReportKind)}>
          {KINDS.map((item) => (
            <option key={item} value={item}>{t(`reports.kinds.${item}`)}</option>
          ))}
        </NativeSelect>
      )}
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
      {kind === 'MARGIN' || kind === 'ABC' ? <p className="text-sm text-muted-foreground">{t('reports.marginHint')}</p> : null}
      <div className="grid gap-3 sm:grid-cols-[10rem_10rem_auto] sm:items-end">
        <div className="grid gap-2">
          <Label htmlFor="report-from">{t('finance.from')}</Label>
          <Input id="report-from" type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </div>
        <div className="grid gap-2">
          <Label htmlFor="report-to">{t('finance.to')}</Label>
          <Input id="report-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </div>
        <label className="flex h-10 items-center gap-2 text-sm">
          <Checkbox checked={allStores} onCheckedChange={(value) => setAllStores(value === true)} />
          {t('dashboard.allStores')}
        </label>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button size="sm" variant="outline" loading={exporting === 'csv'} disabled={exporting !== null} onClick={() => void download('csv')}>
          CSV
        </Button>
        <Button size="sm" variant="outline" loading={exporting === 'xlsx'} disabled={exporting !== null} onClick={() => void download('xlsx')}>
          XLSX
        </Button>
        <Button size="sm" variant="outline" loading={exporting === 'pdf'} disabled={exporting !== null} onClick={() => void download('pdf')}>
          PDF
        </Button>
      </div>
      {query.isPending ? (
        <div className="overflow-hidden rounded-lg border bg-card p-4" aria-busy="true" aria-label={t('common.loading')}>
          <Skeleton className="mb-3 h-4 w-1/3" />
          <Skeleton className="mb-2 h-4 w-full" />
          <Skeleton className="mb-2 h-4 w-full" />
          <Skeleton className="h-4 w-2/3" />
        </div>
      ) : query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} />
      ) : (
        <div className="overflow-hidden rounded-lg border bg-card">
          {wide ? null : (
            <ul className="divide-y">
              {(query.data?.rows ?? []).map((row) => (
                <li key={row.join('|')} className="grid gap-1 p-4 text-sm">
                  <span className="font-medium">{displayReportCell(row[0] ?? '', t)}</span>
                  {(query.data?.headers ?? []).slice(1).map((header, index) => (
                    <span key={header} className="text-muted-foreground">
                      {header}: {displayReportCell(row[index + 1] ?? '', t)}
                    </span>
                  ))}
                </li>
              ))}
            </ul>
          )}
          {wide ? (
          <Table>
            <caption className="sr-only">{t('reports.tableCaption')}</caption>
            <TableHeader>
              <TableRow>
                {(query.data?.headers ?? []).map((header) => (
                  <TableHead key={header}>{header}</TableHead>
                ))}
              </TableRow>
            </TableHeader>
            <TableBody>
              {(query.data?.rows ?? []).map((row) => (
                <TableRow key={row.join('|')}>
                  {row.map((cell, index) => {
                    const money = /^-?\d+\.\d{2}$/.test(cell)
                    return (
                      <TableCell key={`${row[0]}-${index}`} className={money ? 'tabular-nums' : undefined}>
                        {displayReportCell(cell, t)}
                      </TableCell>
                    )
                  })}
                </TableRow>
              ))}
            </TableBody>
          </Table>
          ) : null}
          {query.data && query.data.rows.length === 0 ? <EmptyState title={t('reports.empty')} /> : null}
        </div>
      )}
    </div>
  )
}

const REPORT_STATUSES = [
  'OPEN',
  'SETTLED',
  'CANCELLED',
  'COMPLETED',
  'PENDING',
  'CONFIRMED',
  'DRAFT',
  'RECEBER',
  'PAGAR',
] as const

function displayReportCell(cell: string, t: (key: `reports.statuses.${(typeof REPORT_STATUSES)[number]}`) => string) {
  if (/^-?\d+\.\d{2}$/.test(cell)) return formatMoney(cell)
  if ((REPORT_STATUSES as readonly string[]).includes(cell)) {
    return t(`reports.statuses.${cell as (typeof REPORT_STATUSES)[number]}`)
  }
  return cell
}
