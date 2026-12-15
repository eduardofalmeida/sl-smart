import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ActiveStatusFilter } from '@/components/data-table/active-status-filter'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { formatMoney } from '@/lib/format'
import { catalogApi, catalogKeys, type PriceRule, type PriceRuleFilters } from '../api/catalog-api'
import { PromotionFormSheet } from '../components/promotion-form-sheet'
import { StatusBadge } from '../components/status-badge'

function RuleActions({
  rule,
  onEdit,
  onToggle,
}: {
  rule: PriceRule
  onEdit: () => void
  onToggle: () => void
}) {
  const { t } = useTranslation()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: rule.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {rule.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {rule.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

export function PromotionsPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [filters, setFilters] = React.useState<PriceRuleFilters>({})
  const [sort, setSort] = React.useState('name,asc')
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [editing, setEditing] = React.useState<{ rule?: PriceRule } | null>(null)
  const [toggling, setToggling] = React.useState<PriceRule | null>(null)

  const query = useQuery({
    queryKey: catalogKeys.priceRules(filters, { page, size, sort }),
    queryFn: () => catalogApi.listPriceRules(filters, { page, size, sort }),
    placeholderData: keepPreviousData,
  })

  const toggleStatus = async (rule: PriceRule) => {
    await (rule.active ? catalogApi.deactivatePriceRule(rule.id) : catalogApi.activatePriceRule(rule.id))
    await queryClient.invalidateQueries({ queryKey: ['catalog', 'price-rules'] })
    toast.success(rule.active ? t('catalog.promotions.deactivated') : t('catalog.promotions.activated'))
  }

  const columns: ColumnDef<PriceRule, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.name}</span>
          <span className="text-xs text-muted-foreground">
            {t(`catalog.discountTypes.${row.original.discountType}`)} ·{' '}
            {row.original.discountType === 'PERCENT'
              ? `${row.original.discountValue}%`
              : formatMoney(row.original.discountValue)}
          </span>
        </div>
      ),
    },
    {
      header: t('catalog.promotions.period'),
      cell: ({ row }) => {
        const start = row.original.startDate ?? '—'
        const end = row.original.endDate ?? '—'
        const days = row.original.daysOfWeek.length
          ? row.original.daysOfWeek.map((day) => t(`catalog.days.${day}`)).join(', ')
          : t('catalog.promotions.everyDay')
        const time = row.original.startTime && row.original.endTime ? `${row.original.startTime}–${row.original.endTime}` : ''
        return (
          <div className="flex flex-col">
            <span>{`${start} → ${end}`}</span>
            <span className="text-xs text-muted-foreground">{[days, time].filter(Boolean).join(' · ')}</span>
          </div>
        )
      },
    },
    {
      header: t('catalog.promotions.targets'),
      cell: ({ row }) => t('catalog.promotions.targetCount', { count: row.original.targets.length }),
    },
    {
      header: t('catalog.promotions.stores'),
      cell: ({ row }) =>
        row.original.allStores ? t('catalog.promotions.allStores') : row.original.stores.map((store) => store.name).join(', '),
    },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <RuleActions rule={row.original} onEdit={() => setEditing({ rule: row.original })} onToggle={() => setToggling(row.original)} />
        </div>
      ),
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('catalog.promotions.title')}
        description={t('catalog.promotions.description')}
        actions={
          <Button onClick={() => setEditing({})}>
            <Plus aria-hidden="true" />
            {t('catalog.promotions.new')}
          </Button>
        }
      />
      <FilterBar
        search={filters.search ?? ''}
        onSearchChange={(search) => {
          setFilters((current) => ({ ...current, search: search || undefined }))
          setPage(0)
        }}
        searchPlaceholder={t('catalog.promotions.searchPlaceholder')}
      >
        <ActiveStatusFilter
          value={filters.active}
          onChange={(active) => {
            setFilters((current) => ({ ...current, active }))
            setPage(0)
          }}
        />
        <Select value={sort} onValueChange={(value) => { setSort(value); setPage(0) }}>
          <SelectTrigger className="w-52" aria-label={t('catalog.promotions.sortBy')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="name,asc">{t('catalog.promotions.sortName')}</SelectItem>
            <SelectItem value="createdAt,desc">{t('catalog.promotions.sortNewest')}</SelectItem>
            <SelectItem value="startDate,asc">{t('catalog.promotions.sortStart')}</SelectItem>
          </SelectContent>
        </Select>
      </FilterBar>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(rule) => rule.id}
          loading={query.isPending}
          emptyTitle={t('catalog.promotions.empty')}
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
          renderMobileCard={(rule) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{rule.name}</span>
                <StatusBadge active={rule.active} />
              </div>
              <RuleActions rule={rule} onEdit={() => setEditing({ rule })} onToggle={() => setToggling(rule)} />
            </div>
          )}
        />
      )}
      <PromotionFormSheet open={editing !== null} onOpenChange={(open) => !open && setEditing(null)} rule={editing?.rule} />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('catalog.promotions.deactivateTitle') : t('catalog.promotions.activateTitle')}
        description={
          toggling?.active
            ? t('catalog.promotions.deactivateDescription', { name: toggling.name })
            : t('catalog.promotions.activateDescription', { name: toggling?.name ?? '' })
        }
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
    </div>
  )
}
