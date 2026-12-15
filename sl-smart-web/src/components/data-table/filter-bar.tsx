import * as React from 'react'
import { Search, X } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'

interface FilterBarProps {
  search: string
  onSearchChange: (value: string) => void
  searchPlaceholder?: string
  /** Atraso para propagar a busca, evitando uma requisição por tecla. */
  debounceMs?: number
  /** Filtros adicionais (selects, datas, etc.). */
  children?: React.ReactNode
  onClear?: () => void
  className?: string
}

export function FilterBar({
  search,
  onSearchChange,
  searchPlaceholder,
  debounceMs = 300,
  children,
  onClear,
  className,
}: FilterBarProps) {
  const { t } = useTranslation()
  const [draft, setDraft] = React.useState(search)
  const [syncedSearch, setSyncedSearch] = React.useState(search)
  const timerRef = React.useRef<number | undefined>(undefined)

  // Valor externo alterado (ex.: limpar filtros): o rascunho acompanha.
  if (search !== syncedSearch) {
    setSyncedSearch(search)
    setDraft(search)
  }

  React.useEffect(() => () => window.clearTimeout(timerRef.current), [])

  const handleChange = (value: string) => {
    setDraft(value)
    window.clearTimeout(timerRef.current)
    timerRef.current = window.setTimeout(() => onSearchChange(value), debounceMs)
  }

  const handleClear = () => {
    window.clearTimeout(timerRef.current)
    onClear?.()
  }

  const placeholder = searchPlaceholder ?? t('common.search')

  return (
    <div className={cn('flex flex-col gap-2 sm:flex-row sm:items-center', className)}>
      <div className="relative flex-1 sm:max-w-sm">
        <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
        <Input
          type="search"
          value={draft}
          onChange={(event) => handleChange(event.target.value)}
          placeholder={placeholder}
          aria-label={placeholder}
          className="pl-9"
        />
      </div>
      {children && <div className="flex flex-wrap items-center gap-2">{children}</div>}
      {onClear && (
        <Button variant="ghost" size="sm" onClick={handleClear} className="sm:ml-auto">
          <X aria-hidden="true" />
          {t('common.clearFilters')}
        </Button>
      )}
    </div>
  )
}
