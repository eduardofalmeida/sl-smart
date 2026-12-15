import type { Authorization } from './hooks/use-current-user'
import type { Permission } from './types'

/** Requisito de acesso de uma tela ou item de menu. Sem requisito: qualquer usuário autenticado. */
export interface AccessRule {
  permission?: Permission
  /** Exclusivo do administrador da plataforma. */
  platformAdmin?: boolean
}

export function isAllowed(auth: Pick<Authorization, 'isPlatformAdmin' | 'can'>, rule: AccessRule | undefined): boolean {
  if (!rule) return true
  if (rule.platformAdmin) return auth.isPlatformAdmin
  if (rule.permission) return !auth.isPlatformAdmin && auth.can(rule.permission)
  return true
}
