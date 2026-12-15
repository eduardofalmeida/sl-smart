import { isAllowed } from '@/features/auth/access'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { applyDashboardEntry, applyPlatformEntry, getNavItems, type NavItem } from './nav-items'

/** Itens de navegação visíveis para o usuário atual. */
export function useNavItems(): NavItem[] {
  const auth = useAuthorization()
  const items = getNavItems({ isAllowed: (rule) => isAllowed(auth, rule) })
  return applyPlatformEntry(applyDashboardEntry(items, auth.can(PERMISSIONS.reportsView)), auth.isPlatformAdmin)
}
