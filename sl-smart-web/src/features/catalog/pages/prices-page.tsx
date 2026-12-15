import * as React from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTablePagination } from '@/components/data-table/data-table-pagination'
import { FilterBar } from '@/components/data-table/filter-bar'
import { QueryError } from '@/components/feedback/query-error'
import { EmptyState } from '@/components/feedback/empty-state'
import { PageHeader } from '@/components/layout/page-header'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { formatMoney, maskDecimal, moneyInput, parseDecimal } from '@/lib/format'
import { refreshSellableCatalog } from '@/features/pos/api/pos-api'
import { catalogApi, catalogKeys, type ProductFilters, type StorePriceRow } from '../api/catalog-api'
import { categoryFilterOptions } from '../category-options'

const ALL = 'ALL'

export function PricesPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [filters, setFilters] = React.useState<ProductFilters>({})
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [draftPrices, setDraftPrices] = React.useState<Record<string, string>>({})
  const [draftAvailability, setDraftAvailability] = React.useState<Record<string, boolean>>({})

  const query = useQuery({
    queryKey: catalogKeys.storePrices(filters, { page, size }),
    queryFn: () => catalogApi.listStorePrices(filters, { page, size }),
    placeholderData: keepPreviousData,
  })
  const categories = useQuery({ queryKey: catalogKeys.categories, queryFn: catalogApi.listCategories, staleTime: 60_000 })
  const rows = query.data?.content ?? []
  const dirty = Object.keys(draftPrices).length > 0 || Object.keys(draftAvailability).length > 0

  const save = useMutation({
    mutationFn: () =>
      catalogApi.updateStorePrices({
        prices: Object.entries(draftPrices).map(([variantId, draft]) => ({
          variantId,
          salePrice: parseDecimal(draft) ?? null,
        })),
        availability: Object.entries(draftAvailability).map(([productId, available]) => ({ productId, available })),
      }),
    onSuccess: async () => {
      setDraftPrices({})
      setDraftAvailability({})
      await queryClient.invalidateQueries({ queryKey: ['catalog', 'store-prices'] })
      await refreshSellableCatalog(queryClient)
      toast.success(t('catalog.prices.saved'))
    },
    onError: (error) => toastApiError(error),
  })

  const updateFilters = (patch: Partial<ProductFilters>) => {
    setFilters((current) => ({ ...current, ...patch }))
    setPage(0)
  }

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('catalog.prices.title')}
        description={t('catalog.prices.description')}
        actions={
          <>
            {dirty ? (
              <Button
                variant="outline"
                onClick={() => {
                  setDraftPrices({})
                  setDraftAvailability({})
                }}
                disabled={save.isPending}
              >
                {t('catalog.prices.discard')}
              </Button>
            ) : null}
            <Button onClick={() => save.mutate()} loading={save.isPending} disabled={!dirty}>
              <Save aria-hidden="true" />
              {t('common.save')}
            </Button>
          </>
        }
      />
      <FilterBar
        search={filters.search ?? ''}
        onSearchChange={(search) => updateFilters({ search: search || undefined })}
        searchPlaceholder={t('catalog.products.searchPlaceholder')}
        onClear={
          filters.search || filters.categoryId
            ? () => {
                setFilters({})
                setPage(0)
              }
            : undefined
        }
      >
        <Select
          value={filters.categoryId ?? ALL}
          onValueChange={(value) => updateFilters({ categoryId: value === ALL ? undefined : value })}
        >
          <SelectTrigger className="w-48" aria-label={t('catalog.category')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('catalog.allCategories')}</SelectItem>
            {categoryFilterOptions(categories.data ?? []).map((category) => (
              <SelectItem key={category.value} value={category.value}>
                {category.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </FilterBar>
      {dirty ? <Alert variant="warning">{t('catalog.prices.unsaved')}</Alert> : null}
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : query.isPending ? (
        <div className="overflow-hidden rounded-lg border bg-card p-4" aria-busy="true" aria-label={t('common.loading')}>
          <Skeleton className="mb-3 h-4 w-2/3" />
          <Skeleton className="mb-2 h-10 w-full" />
          <Skeleton className="h-10 w-full" />
        </div>
      ) : rows.length === 0 ? (
        <EmptyState title={t('catalog.prices.empty')} />
      ) : (
        <div className="overflow-hidden rounded-lg border bg-card">
          <ul className="divide-y">
            {rows.map((row) => (
              <PriceRow
                key={row.productId}
                row={row}
                available={draftAvailability[row.productId] ?? row.available}
                prices={draftPrices}
                onAvailable={(value) =>
                  setDraftAvailability((current) => {
                    const next = { ...current }
                    if (value === row.available) delete next[row.productId]
                    else next[row.productId] = value
                    return next
                  })
                }
                onPrice={(variantId, value, original) =>
                  setDraftPrices((current) => {
                    const next = { ...current }
                    if (value === original) delete next[variantId]
                    else next[variantId] = value
                    return next
                  })
                }
              />
            ))}
          </ul>
          <div className="border-t px-3">
            <DataTablePagination
              page={page}
              pageSize={size}
              totalElements={query.data?.totalElements ?? 0}
              onPageChange={setPage}
              onPageSizeChange={(next) => {
                setSize(next)
                setPage(0)
              }}
            />
          </div>
        </div>
      )}
    </div>
  )
}

function PriceRow({
  row,
  available,
  prices,
  onAvailable,
  onPrice,
}: {
  row: StorePriceRow
  available: boolean
  prices: Record<string, string>
  onAvailable: (value: boolean) => void
  onPrice: (variantId: string, value: string, original: string) => void
}) {
  const { t } = useTranslation()
  return (
    <li className="grid gap-3 p-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="font-medium">{row.productName}</p>
          <p className="text-xs text-muted-foreground">{row.categoryName}</p>
        </div>
        <label className="flex items-center gap-2 text-sm">
          <Checkbox checked={available} onCheckedChange={(checked) => onAvailable(checked === true)} />
          {t('catalog.prices.available')}
        </label>
      </div>
      <div className="grid gap-3">
        {row.variants.map((variant) => {
          const original = moneyInput(variant.storePrice)
          const draft = prices[variant.variantId] ?? original
          const base = moneyInput(variant.basePrice)
          return (
            <div key={variant.variantId} className="grid gap-1 sm:grid-cols-[1fr_8rem_10rem] sm:items-center sm:gap-3">
              <p className="text-sm">
                {variant.name || t('catalog.products.defaultVariant')}
                {variant.code ? ` · ${variant.code}` : ''}
              </p>
              <p className="text-xs text-muted-foreground">
                {t('catalog.prices.base')}: {formatMoney(variant.basePrice)}
              </p>
              <div className="grid gap-1">
                <Label htmlFor={`price-${variant.variantId}`} className="sr-only">
                  {t('catalog.prices.storePrice')}
                </Label>
                <MoneyInput
                  id={`price-${variant.variantId}`}
                  value={maskDecimal(draft, 2)}
                  onChange={(event) => onPrice(variant.variantId, maskDecimal(event.target.value, 2), original)}
                  placeholder={t('catalog.prices.useBase')}
                />
                {draft !== '' && draft !== base ? (
                  <p className="text-xs text-muted-foreground">{t('catalog.prices.differsFromBase')}</p>
                ) : null}
              </div>
            </div>
          )
        })}
      </div>
    </li>
  )
}
