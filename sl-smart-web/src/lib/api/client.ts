import axios, { AxiosHeaders, type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { env } from '@/config/env'
import { useSessionStore } from '@/stores/session-store'
import { ApiError } from './api-error'
import { REFRESH_PATH, refreshAccessToken } from './session-refresh'

declare module 'axios' {
  interface AxiosRequestConfig {
    /** Não tentar renovar a sessão em caso de 401 (ex.: login). */
    skipAuthRefresh?: boolean
    /** Não enviar Authorization (ex.: login: um token vencido faria a API recusar a requisição). */
    skipAuthHeader?: boolean
    /** Não enviar X-Store-Id (rotas que não dependem de loja). */
    skipStoreHeader?: boolean
  }
}

interface RetriableConfig extends InternalAxiosRequestConfig {
  _authRetried?: boolean
}

export const HEADERS = {
  storeId: 'X-Store-Id',
  requestId: 'X-Request-Id',
} as const

const PUBLIC_PREFIX = '/public/'
const STORE_ACCESS_DENIED = 'STORE_ACCESS_DENIED'

type StoreAccessDeniedListener = () => void
const storeAccessDeniedListeners = new Set<StoreAccessDeniedListener>()

/** Notifica quando a API recusa a loja ativa (desativada ou acesso removido). */
export function onStoreAccessDenied(listener: StoreAccessDeniedListener): () => void {
  storeAccessDeniedListeners.add(listener)
  return () => storeAccessDeniedListeners.delete(listener)
}

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15_000,
  withCredentials: true,
  headers: { Accept: 'application/json' },
})

apiClient.interceptors.request.use((config) => {
  const headers = AxiosHeaders.from(config.headers)
  const { accessToken, activeStoreId } = useSessionStore.getState()

  if (!headers.has(HEADERS.requestId)) {
    headers.set(HEADERS.requestId, crypto.randomUUID())
  }
  if (accessToken && !config.skipAuthHeader && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${accessToken}`)
  }
  const isPublic = config.url?.startsWith(PUBLIC_PREFIX) ?? false
  if (activeStoreId && !isPublic && !config.skipStoreHeader && !headers.has(HEADERS.storeId)) {
    headers.set(HEADERS.storeId, activeStoreId)
  }

  config.headers = headers
  return config
})

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined

    if (shouldRefresh(error, config)) {
      config._authRetried = true
      try {
        const newToken = await refreshAccessToken()
        const headers = AxiosHeaders.from(config.headers)
        headers.set('Authorization', `Bearer ${newToken}`)
        config.headers = headers
        return apiClient.request(config)
      } catch {
        return Promise.reject(ApiError.from(error))
      }
    }

    const apiError = ApiError.from(error)
    if (apiError.code === STORE_ACCESS_DENIED) {
      useSessionStore.getState().setActiveStore(null)
      storeAccessDeniedListeners.forEach((listener) => listener())
    }
    return Promise.reject(apiError)
  },
)

function shouldRefresh(error: AxiosError, config: RetriableConfig | undefined): config is RetriableConfig {
  if (!config || error.response?.status !== 401) return false
  if (config._authRetried || config.skipAuthRefresh) return false
  if (config.url?.startsWith(REFRESH_PATH) || config.url?.startsWith(PUBLIC_PREFIX)) return false
  return useSessionStore.getState().hasSession
}
