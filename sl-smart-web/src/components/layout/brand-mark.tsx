import { useTranslation } from 'react-i18next'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { cn } from '@/lib/utils'
import { useSessionStore } from '@/stores/session-store'

export function BrandMark({ collapsed = false, className }: { collapsed?: boolean; className?: string }) {
  const { t } = useTranslation()
  const { user } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const store = user?.stores.find((item) => item.id === activeStoreId) ?? user?.stores[0]
  const logoUrl = store?.logoUrl
  const label = store?.name?.trim() || 'SL Smart'

  if (logoUrl) {
    return (
      <div className={cn('flex min-w-0 items-center gap-2.5', className)}>
        <img
          src={logoUrl}
          alt={t('nav.storeLogo', { name: label })}
          className="size-9 shrink-0 rounded-lg object-cover ring-1 ring-border"
        />
        {!collapsed && <span className="truncate text-[15px] font-semibold tracking-tight">{label}</span>}
      </div>
    )
  }

  return (
    <div className={cn('flex items-center gap-2.5', className)}>
      <div
        aria-hidden="true"
        className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-brand-mark text-sm font-black tracking-tight text-brand-mark-foreground"
      >
        SL
      </div>
      {!collapsed && (
        <span className="text-[15px] font-semibold tracking-tight">SL Smart</span>
      )}
    </div>
  )
}
