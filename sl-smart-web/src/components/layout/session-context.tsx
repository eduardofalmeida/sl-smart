import { useTranslation } from 'react-i18next'
import { StoreSwitcher } from '@/features/auth/components/store-switcher'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'

/** Nome da empresa na sessão. Administrador da plataforma vê o rótulo Plataforma. */
export function CompanyName({ className }: { className?: string }) {
  const { t } = useTranslation()
  const { user, isPlatformAdmin } = useAuthorization()
  if (!user) return null
  const label = isPlatformAdmin ? t('auth.platformContext') : user.tenant?.tradeName
  if (!label) return null
  return (
    <p className={className} title={label}>
      <span className="sr-only">{t('auth.currentCompany')} </span>
      {label}
    </p>
  )
}

/** Empresa somente leitura e loja ativa. A troca de loja continua no seletor. */
export function SessionContext() {
  const { user } = useAuthorization()
  const stores = user?.stores ?? []
  return (
    <div className="flex min-w-0 items-center gap-2">
      <CompanyName className="hidden max-w-44 truncate text-sm font-medium sm:inline" />
      {stores.length > 0 ? (
        <span aria-hidden="true" className="hidden text-sm text-muted-foreground sm:inline">
          /
        </span>
      ) : null}
      <StoreSwitcher />
    </div>
  )
}
