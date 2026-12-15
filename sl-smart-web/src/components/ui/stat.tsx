import { cn } from '@/lib/utils'

/** Número de leitura. O destaque usa a tinta da marca; os demais ficam na superfície, sem card extra. */
export function Stat({
  label,
  value,
  detail,
  emphasis = false,
}: {
  label: string
  value: string
  detail?: string
  emphasis?: boolean
}) {
  return (
    <div className={emphasis ? 'rounded-lg bg-foreground p-4 text-background' : 'rounded-lg border bg-card p-4'}>
      <p className={emphasis ? 'text-sm text-background/70' : 'text-sm text-muted-foreground'}>{label}</p>
      <p
        className={cn(
          'mt-1 font-semibold break-words tabular-nums',
          emphasis ? 'text-2xl sm:text-3xl' : 'text-xl sm:text-2xl',
        )}
      >
        {value}
      </p>
      {detail ? (
        <p className={emphasis ? 'mt-1 text-sm text-background/70' : 'mt-1 text-sm text-muted-foreground'}>{detail}</p>
      ) : null}
    </div>
  )
}
