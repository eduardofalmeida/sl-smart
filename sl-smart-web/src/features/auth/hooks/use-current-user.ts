import { useQuery } from '@tanstack/react-query'
import { useSessionStore } from '@/stores/session-store'
import { authApi, authKeys } from '../api/auth-api'
import type { CurrentUser, Permission } from '../types'

export function useCurrentUser() {
  const accessToken = useSessionStore((state) => state.accessToken)
  return useQuery({
    queryKey: authKeys.me,
    queryFn: authApi.me,
    enabled: !!accessToken,
    staleTime: 60_000,
  })
}

export interface Authorization {
  user: CurrentUser | undefined
  isPlatformAdmin: boolean
  can: (permission: Permission) => boolean
}

/**
 * Autorização para a interface (exibir menus e telas). A API valida tudo novamente:
 * esconder um item aqui é conveniência, não segurança.
 */
export function useAuthorization(): Authorization {
  const { data: user } = useCurrentUser()
  return {
    user,
    isPlatformAdmin: user?.type === 'PLATFORM_ADMIN',
    can: (permission) => user?.permissions.includes(permission) ?? false,
  }
}
