import type * as React from 'react'
import { Input } from './input'
import { Label } from './label'

type SearchInputProps = React.InputHTMLAttributes<HTMLInputElement> & {
  [key: `data-${string}`]: string | undefined
}

export type { SearchInputProps }

export interface SearchSuggestion {
  id: string
  label: string
  detail?: string
}

interface SearchSuggestionListProps {
  id: string
  label: string
  value: string
  onValueChange: (value: string) => void
  placeholder?: string
  /** A lista só aparece quando a busca já passou do limiar definido por quem chama. */
  open: boolean
  loading?: boolean
  loadingLabel?: string
  emptyLabel?: string
  options: readonly SearchSuggestion[]
  onSelect: (id: string) => void
  /** Texto entre o campo e a lista, como o cliente já escolhido. */
  hint?: React.ReactNode
  inputProps?: SearchInputProps
}

/** Campo de busca com a lista de sugestões. A consulta fica em quem chama. */
export function SearchSuggestionList({
  id,
  label,
  value,
  onValueChange,
  placeholder,
  open,
  loading = false,
  loadingLabel,
  emptyLabel,
  options,
  onSelect,
  hint,
  inputProps,
}: SearchSuggestionListProps) {
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>{label}</Label>
      <Input
        {...inputProps}
        id={id}
        type="search"
        value={value}
        autoComplete="off"
        placeholder={placeholder}
        onChange={(event) => onValueChange(event.target.value)}
      />
      {hint}
      {open && (
        <ul className="max-h-40 overflow-y-auto rounded-lg border bg-card" role="listbox" aria-label={label}>
          {loading && loadingLabel ? <li className="px-3 py-2 text-sm text-muted-foreground">{loadingLabel}</li> : null}
          {!loading && options.length === 0 && emptyLabel ? (
            <li className="px-3 py-2 text-sm text-muted-foreground">{emptyLabel}</li>
          ) : null}
          {options.map((option) => (
            <li key={option.id}>
              <button
                type="button"
                className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-sm hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
                onClick={() => onSelect(option.id)}
              >
                <span>{option.label}</span>
                {option.detail ? <span className="text-muted-foreground">{option.detail}</span> : null}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
