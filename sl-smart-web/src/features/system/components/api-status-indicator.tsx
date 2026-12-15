import { useTranslation } from 'react-i18next'
import { SimpleTooltip } from '@/components/ui/tooltip'
import { cn } from '@/lib/utils'
import { useSystemStatus } from '../hooks/use-system-status'

/** Indicador compacto de conectividade com a API, exibido na topbar. Clicar força nova verificação. */
export function ApiStatusIndicator({ className }: { className?: string }) {
  const { t } = useTranslation()
  const { data, isPending, isError, isFetching, refetch } = useSystemStatus()

  const state = isPending ? 'checking' : isError ? 'offline' : 'online'
  const label = t(`system.${state}`)
  const tooltip = data && !isError ? `${label} · v${data.version} · ${data.latencyMs} ms` : label

  return (
    <SimpleTooltip content={tooltip}>
      <button
        type="button"
        onClick={() => refetch()}
        disabled={isFetching}
        aria-label={`${label}. ${t('system.recheck')}`}
        className={cn(
          'inline-flex items-center gap-2 rounded-full border px-2.5 py-1 text-xs font-medium text-muted-foreground transition-colors hover:bg-accent disabled:cursor-progress',
          className,
        )}
      >
        <span
          aria-hidden="true"
          className={cn(
            'size-2 rounded-full',
            state === 'online' && 'bg-success',
            state === 'offline' && 'bg-destructive',
            (state === 'checking' || isFetching) && 'animate-pulse',
            state === 'checking' && 'bg-warning',
          )}
        />
        <span className="hidden lg:inline">{label}</span>
      </button>
    </SimpleTooltip>
  )
}
