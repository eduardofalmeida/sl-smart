import { useTranslation } from 'react-i18next'
import { SegmentedControl } from '@/components/ui/segmented-control'
import type { PosCategory } from '../api/pos-api'

export const ALL_CATEGORIES = 'ALL'

interface CategoryFilterProps {
  categories: PosCategory[]
  /** `undefined` significa todas. */
  value: string | undefined
  onChange: (value: string | undefined) => void
  /** Opções antes das categorias (por exemplo, favoritos do PDV). */
  extraOptions?: Array<{ value: string; label: string }>
  size?: 'md' | 'touch'
}

/** Filtro de categorias em uma linha com rolagem. Usado no PDV, na comanda e no quiosque. */
export function CategoryFilter({ categories, value, onChange, extraOptions = [], size = 'touch' }: CategoryFilterProps) {
  const { t } = useTranslation()
  return (
    <SegmentedControl
      scroll
      label={t('pos.categories')}
      value={value ?? ALL_CATEGORIES}
      onValueChange={(next) => onChange(next === ALL_CATEGORIES ? undefined : next)}
      size={size}
      options={[
        { value: ALL_CATEGORIES, label: t('pos.allCategories') },
        ...extraOptions,
        ...categories.map((category) => ({ value: category.id, label: category.name })),
      ]}
    />
  )
}
