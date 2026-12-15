import { cn } from '@/lib/utils'

/** Título de seção das telas de gestão. `h2` para a faixa; `h3` para o bloco dentro dela. */
export function SectionHeading({
  id,
  title,
  description,
  as = 'h2',
  className,
}: {
  id?: string
  title: string
  description?: string
  as?: 'h2' | 'h3'
  className?: string
}) {
  const Title = as
  return (
    <div className={className}>
      <Title id={id} className={cn('font-semibold tracking-tight', as === 'h2' ? 'text-lg' : 'text-base')}>
        {title}
      </Title>
      {description ? <p className="text-sm text-muted-foreground">{description}</p> : null}
    </div>
  )
}
