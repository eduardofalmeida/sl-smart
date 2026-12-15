import axios, { isAxiosError } from 'axios'
import { env } from '@/config/env'
import { useSessionStore } from '@/stores/session-store'

export const REFRESH_PATH = '/auth/refresh'
export const LOGOUT_PATH = '/auth/logout'

/** Outra aba/requisição rotacionou o refresh token instantes antes; o cookie novo já está no navegador. */
const ROTATED_CODE = 'REFRESH_TOKEN_ROTATED'
const ROTATED_RETRY_DELAY_MS = 250

interface RefreshResponse {
  accessToken: string
}

/**
 * Cliente sem interceptors, usado apenas para renovar e encerrar a sessão.
 * `withCredentials` envia o cookie httpOnly do refresh token; nunca envia Authorization.
 */
export const refreshClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15_000,
  withCredentials: true,
  headers: { Accept: 'application/json' },
})

type SessionExpiredListener = () => void
const sessionExpiredListeners = new Set<SessionExpiredListener>()

/** Registra uma ação para quando a sessão não puder ser renovada (ex.: redirecionar ao login). */
export function onSessionExpired(listener: SessionExpiredListener): () => void {
  sessionExpiredListeners.add(listener)
  return () => sessionExpiredListeners.delete(listener)
}

let inFlightRefresh: Promise<string> | null = null

/**
 * Renova o access token garantindo uma única chamada simultânea (single-flight): várias requisições
 * que recebem 401 ao mesmo tempo aguardam a mesma renovação. Isso é obrigatório com refresh token
 * rotativo, pois uma segunda renovação com o token antigo seria detectada como reutilização.
 */
export function refreshAccessToken(): Promise<string> {
  inFlightRefresh ??= performRefresh().finally(() => {
    inFlightRefresh = null
  })
  return inFlightRefresh
}

async function performRefresh(): Promise<string> {
  try {
    const data = await requestRefresh()
    useSessionStore.getState().setAccessToken(data.accessToken)
    return data.accessToken
  } catch (error) {
    useSessionStore.getState().clearSession()
    sessionExpiredListeners.forEach((listener) => listener())
    throw error
  }
}

async function requestRefresh(): Promise<RefreshResponse> {
  try {
    return await postRefresh()
  } catch (error) {
    if (!isRotatedConflict(error)) throw error
    await new Promise((resolve) => setTimeout(resolve, ROTATED_RETRY_DELAY_MS))
    return postRefresh()
  }
}

async function postRefresh(): Promise<RefreshResponse> {
  const { data } = await refreshClient.post<RefreshResponse>(REFRESH_PATH)
  if (!data?.accessToken) {
    throw new Error('Resposta de renovação sem access token')
  }
  return data
}

function isRotatedConflict(error: unknown): boolean {
  if (!isAxiosError(error) || error.response?.status !== 409) return false
  const body = error.response.data as { code?: string } | undefined
  return body?.code === ROTATED_CODE
}

/** Revoga a sessão no servidor (cookie) sem depender do access token, que pode já ter expirado. */
export async function revokeSession(): Promise<void> {
  try {
    await refreshClient.post(LOGOUT_PATH)
  } finally {
    useSessionStore.getState().clearSession()
  }
}
