import { useTranslation } from 'react-i18next'
import { useLocation } from 'react-router-dom'
import { NAV_GROUPS, adminBreadcrumb } from '@/navigation/nav-items'
import { useNavItems } from '@/navigation/use-nav-items'

/** Trilha de grupo e destino nas telas de gestão. Operação não entra aqui. */
export function AppBreadcrumb() {
  const { t } = useTranslation()
  const { pathname } = useLocation()
  const crumb = adminBreadcrumb(pathname, useNavItems())
  if (!crumb) return null

  return (
    <nav aria-label={t('nav.breadcrumb')}>
      <ol className="flex min-w-0 items-center gap-1.5 text-sm text-muted-foreground">
        <li className="truncate">{t(NAV_GROUPS[crumb.group].labelKey)}</li>
        <li aria-hidden="true">/</li>
        <li className="truncate font-medium text-foreground" aria-current="page">
          {t(crumb.labelKey)}
        </li>
      </ol>
    </nav>
  )
}
