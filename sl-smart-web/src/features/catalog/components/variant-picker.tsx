import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { SearchSuggestionList } from '@/components/ui/search-suggestion-list'
import { formatMoney } from '@/lib/format'
import { catalogApi, catalogKeys, type ProductType, type VariantOption } from '../api/catalog-api'

interface VariantPickerProps {
  label: string
  excludeProductId?: string
  /** `null` busca todos os tipos. Padrão: produto comum. */
  type?: ProductType | null
  sellable?: boolean
  trackStock?: boolean
  excludeVariantIds?: string[]
  onSelect: (option: VariantOption) => void
}

export function VariantPicker({
  label,
  excludeProductId,
  type = 'STANDARD',
  sellable,
  trackStock,
  excludeVariantIds = [],
  onSelect,
}: VariantPickerProps) {
  const { t } = useTranslation()
  const [search, setSearch] = React.useState('')
  const deferred = React.useDeferredValue(search.trim())
  const query = useQuery({
    queryKey: catalogKeys.variants({ search: deferred, type, sellable, trackStock, excludeProductId }),
    queryFn: () =>
      catalogApi.searchVariants({
        search: deferred,
        type: type ?? undefined,
        sellable,
        trackStock,
        excludeProductId,
        activeOnly: true,
        size: 15,
      }),
    enabled: deferred.length >= 2,
  })
  const excluded = new Set(excludeVariantIds)
  const options = (query.data?.content ?? []).filter((option) => !excluded.has(option.variantId))

  return (
    <SearchSuggestionList
      id={`variant-search-${label}`}
      label={label}
      value={search}
      onValueChange={setSearch}
      placeholder={t('catalog.variantSearchPlaceholder')}
      open={deferred.length >= 2}
      loading={query.isFetching}
      loadingLabel={t('common.loading')}
      emptyLabel={t('common.noResults')}
      options={options.map((option) => ({
        id: option.variantId,
        label: option.displayName,
        detail: formatMoney(option.salePrice),
      }))}
      onSelect={(variantId) => {
        const option = options.find((item) => item.variantId === variantId)
        if (!option) return
        onSelect(option)
        setSearch('')
      }}
    />
  )
}
