import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Skeleton } from '@/components/ui/skeleton'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { localDay, monthToDateRange, orderedRange, previousRange, shiftDay, todayRange, toInstant, type DayRange } from '@/lib/period'
import { useMediaQuery } from '@/lib/use-media-query'
import { financeApi, financeKeys } from '../api/finance-api'
import { CommissionsPanel, PayablesPanel, ReceivablesPanel } from '../components/finance-accounts'
import { FinanceCatalog } from '../components/finance-catalog'
import { FinanceReadingPanel } from '../components/finance-reading'

type Tab = 'receivables' | 'payables' | 'commissions' | 'catalog'

export function FinancePage() {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.financeManage)
  const initial = React.useMemo(() => monthToDateRange(), [])
  const [from, setFrom] = React.useState(initial.from)
  const [to, setTo] = React.useState(initial.to)
  const [allStores, setAllStores] = React.useState(false)
  const [tab, setTab] = React.useState<Tab>('receivables')
  const wide = useMediaQuery('(min-width: 768px)')
  const tabs: Array<{ value: Tab; label: string }> = [
    { value: 'receivables', label: t('finance.receivables') },
    { value: 'payables', label: t('finance.payables') },
    { value: 'commissions', label: t('finance.commissions') },
    { value: 'catalog', label: t('finance.catalog') },
  ]
  const range = orderedRange(from, to)
  const start = toInstant(range.from, false)
  const end = toInstant(range.to, true)
  const previous = previousRange(range)
  const previousStart = toInstant(previous.from, false)
  const previousEnd = toInstant(previous.to, true)
  const reading = useQuery({
    queryKey: financeKeys.reading(start, end, allStores),
    queryFn: () => financeApi.reading(start, end, allStores),
  })
  const previousDre = useQuery({
    queryKey: financeKeys.dre(previousStart, previousEnd, allStores),
    queryFn: () => financeApi.dre(previousStart, previousEnd, allStores),
  })
  const previousFlow = useQuery({
    queryKey: financeKeys.cashFlow(previousStart, previousEnd, allStores),
    queryFn: () => financeApi.cashFlow(previousStart, previousEnd, allStores),
  })
  const categories = useQuery({ queryKey: financeKeys.categories, queryFn: financeApi.categories })
  const centers = useQuery({ queryKey: financeKeys.costCenters, queryFn: financeApi.costCenters })
  const settings = useQuery({ queryKey: financeKeys.settings, queryFn: financeApi.settings })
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
      <PageHeader title={t('finance.title')} description={t('finance.description')} />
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
            <Label htmlFor="finance-from">{t('finance.from')}</Label>
            <Input id="finance-from" type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="finance-to">{t('finance.to')}</Label>
            <Input id="finance-to" type="date" value={to} onChange={(event) => setTo(event.target.value)} />
          </div>
          <label className="flex h-10 items-center gap-2 text-sm">
            <Checkbox id="finance-all" checked={allStores} onCheckedChange={(value) => setAllStores(value === true)} />
            {t('dashboard.allStores')}
          </label>
        </div>
      </div>
      {reading.isPending ? (
        <div className="grid gap-3 sm:grid-cols-3" aria-busy="true" aria-label={t('common.loading')}>
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : null}
      {reading.isError ? <QueryError error={reading.error} onRetry={() => reading.refetch()} /> : null}
      {reading.data ? (
        <FinanceReadingPanel
          data={reading.data}
          previousDre={previousDre.data}
          previousFlow={previousFlow.data}
        />
      ) : null}
      {wide ? (
        <SegmentedControl
          scroll
          label={t('finance.title')}
          value={tab}
          onValueChange={setTab}
          options={tabs}
        />
      ) : (
        <NativeSelect aria-label={t('finance.title')} value={tab} onChange={(event) => setTab(event.target.value as Tab)}>
          {tabs.map((item) => (
            <option key={item.value} value={item.value}>{item.label}</option>
          ))}
        </NativeSelect>
      )}
      {tab === 'receivables' ? (
        <ReceivablesPanel canManage={canManage} categories={categories.data ?? []} centers={centers.data ?? []} />
      ) : null}
      {tab === 'payables' ? (
        <PayablesPanel canManage={canManage} categories={categories.data ?? []} centers={centers.data ?? []} />
      ) : null}
      {tab === 'commissions' ? <CommissionsPanel canManage={canManage} /> : null}
      {tab === 'catalog' ? (
        <FinanceCatalog
          canManage={canManage}
          categories={categories.data ?? []}
          centers={centers.data ?? []}
          commissionPercent={settings.data?.commissionPercent}
        />
      ) : null}
    </div>
  )
}
