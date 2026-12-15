import type * as React from 'react'
import { ForbiddenPage } from '@/pages/forbidden-page'
import { isAllowed, type AccessRule } from '../access'
import { useAuthorization } from '../hooks/use-current-user'

/** Exibe a tela somente com a permissão exigida; caso contrário, "acesso negado" (a API também recusa). */
export function RequireAccess({ rule, children }: { rule: AccessRule; children: React.ReactNode }) {
  const auth = useAuthorization()
  if (!auth.user) return null
  return isAllowed(auth, rule) ? children : <ForbiddenPage />
}
