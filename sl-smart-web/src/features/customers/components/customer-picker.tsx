import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { SearchSuggestionList, type SearchInputProps } from '@/components/ui/search-suggestion-list'
import { customersApi, customerKeys, type Customer } from '../api/customers-api'

export function CustomerPicker({
  value,
  onChange,
  id = 'customer-picker',
  label,
  inputProps,
}: {
  value?: Customer | null
  onChange: (customer: Customer | null) => void
  id?: string
  label?: string
  inputProps?: SearchInputProps
}) {
  const { t } = useTranslation()
  const [search, setSearch] = useState(value?.name ?? '')
  const query = useQuery({
    queryKey: customerKeys.list(search, { page: 0, size: 8, sort: 'name,asc' }),
    queryFn: () => customersApi.list(search, { page: 0, size: 8, sort: 'name,asc' }),
    enabled: search.trim().length >= 2,
  })
  const options = query.data?.content ?? []

  return (
    <SearchSuggestionList
      id={id}
      label={label ?? t('customers.picker')}
      value={search}
      onValueChange={(next) => {
        setSearch(next)
        if (!next) onChange(null)
      }}
      placeholder={t('customers.searchPlaceholder')}
      open={search.trim().length >= 2}
      loading={query.isFetching}
      loadingLabel={t('common.loading')}
      emptyLabel={t('common.noResults')}
      options={options.map((customer) => ({
        id: customer.id,
        label: customer.document
          ? `${customer.name} · ${customer.document}`
          : customer.phoneHint
            ? `${customer.name} · ${customer.phoneHint}`
            : customer.name,
      }))}
      onSelect={(customerId) => {
        const customer = options.find((item) => item.id === customerId)
        if (!customer) return
        onChange(customer)
        setSearch(customer.name)
      }}
      inputProps={inputProps}
      hint={
        value ? (
          <p className="text-sm text-muted-foreground">
            {value.name}
            {value.creditAvailable ? ` · ${t('customers.creditAvailable')}: ${value.creditAvailable}` : ''}
            {value.loyaltyPoints !== undefined ? ` · ${t('customers.points')}: ${value.loyaltyPoints}` : ''}
          </p>
        ) : null
      }
    />
  )
}
