import * as React from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { RefreshCw } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { toast } from 'sonner'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api/api-error'
import { onStoreAccessDenied } from '@/lib/api/client'
import { onSessionExpired, refreshAccessToken } from '@/lib/api/session-refresh'
import { useSessionStore } from '@/stores/session-store'
import { authKeys } from '../api/auth-api'
import { useCurrentUser } from '../hooks/use-current-user'
import { CHANGE_PASSWORD_PATH, changePasswordPathFor, loginPathFor } from '../paths'
import type { CurrentUser } from '../types'
import { FullPageLoader } from './full-page-loader'

/**
 * Rota protegida. Ao recarregar a página só existe o cookie de refresh: o access token é obtido
 * por renovação antes de qualquer chamada. Sem sessão, redireciona ao login preservando o destino.
 */
export function RequireAuth() {
  const location = useLocation()
  const hasSession = useSessionStore((state) => state.hasSession)
  const accessToken = useSessionStore((state) => state.accessToken)
  const queryClient = useQueryClient()
  const { t } = useTranslation()

  React.useEffect(
    () =>
      onSessionExpired(() => {
        queryClient.clear()
        toast.info(t('auth.sessionExpired'))
      }),
    [queryClient, t],
  )

  React.useEffect(
    () => onStoreAccessDenied(() => void queryClient.invalidateQueries({ queryKey: authKeys.me })),
    [queryClient],
  )

  React.useEffect(() => {
    if (hasSession && !accessToken) {
      refreshAccessToken().catch(() => undefined)
    }
  }, [hasSession, accessToken])

  if (!hasSession) return <Navigate to={loginPathFor(location)} replace />
  if (!accessToken) return <FullPageLoader />
  return <SessionReady />
}

function SessionReady() {
  const location = useLocation()
  const { t } = useTranslation()
  const { data: user, error, isPending, refetch, isFetching } = useCurrentUser()

  useActiveStoreSync(user)

  if (isPending) return <FullPageLoader />
  if (!user) {
    return (
      <div className="mx-auto flex min-h-dvh max-w-md items-center px-4">
        <Alert variant="destructive" title={t('auth.profileLoadError')} className="w-full">
          <p>{ApiError.from(error).message}</p>
          <Button variant="outline" size="sm" className="mt-3" onClick={() => refetch()} loading={isFetching}>
            <RefreshCw aria-hidden="true" />
            {t('common.retry')}
          </Button>
        </Alert>
      </div>
    )
  }
  if (user.passwordChangeRequired && location.pathname !== CHANGE_PASSWORD_PATH) {
    return <Navigate to={changePasswordPathFor(location)} replace />
  }
  return <Outlet />
}

/** Mantém a loja ativa entre as lojas acessíveis; sem seleção válida, usa a primeira. */
function useActiveStoreSync(user: CurrentUser | undefined) {
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const setActiveStore = useSessionStore((state) => state.setActiveStore)

  React.useEffect(() => {
    if (!user) return
    const stores = user.stores
    if (activeStoreId && stores.some((store) => store.id === activeStoreId)) return
    const next = stores[0]?.id ?? null
    if (next !== activeStoreId) setActiveStore(next)
  }, [user, activeStoreId, setActiveStore])
}
