import { cn } from '@/lib/utils'

export interface SegmentedOption<T extends string> {
  value: T
  label: string
  count?: number
}

interface SegmentedControlProps<T extends string> {
  label: string
  value: T
  onValueChange: (value: T) => void
  options: Array<SegmentedOption<T>>
  /** Uma linha com rolagem, para listas longas (relatórios, categorias). */
  scroll?: boolean
  /** `md` tem 40 px, como o campo. `sm` tem 32 px. `touch` tem 44 px, para o balcão. */
  size?: 'sm' | 'md' | 'touch'
  className?: string
  itemClassName?: string
}

/** Escolha única que não compete com o botão de confirmar. */
export function SegmentedControl<T extends string>({
  label,
  value,
  onValueChange,
  options,
  scroll = false,
  size = 'md',
  className,
  itemClassName,
}: SegmentedControlProps<T>) {
  return (
    <div
      role="tablist"
      aria-label={label}
      className={cn(
        'flex gap-1 rounded-lg border bg-muted/50 p-1',
        scroll ? 'max-w-full flex-nowrap overflow-x-auto' : 'flex-wrap',
        className,
      )}
    >
      {options.map((option) => {
        const selected = option.value === value
        return (
          <button
            key={option.value}
            type="button"
            role="tab"
            aria-selected={selected}
            onClick={() => onValueChange(option.value)}
            className={cn(
              'inline-flex shrink-0 items-center gap-1.5 rounded-md font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background',
              size === 'touch' ? 'h-11 px-4 text-sm' : size === 'sm' ? 'h-8 px-3 text-xs' : 'h-10 px-3 text-sm',
              selected ? 'bg-card text-foreground' : 'text-muted-foreground hover:text-foreground',
              itemClassName,
            )}
          >
            {option.label}
            {option.count !== undefined ? (
              <span className="tabular-nums text-muted-foreground">{option.count}</span>
            ) : null}
          </button>
        )
      })}
    </div>
  )
}
