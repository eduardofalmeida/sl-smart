import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '@/stores/session-store'
import { ApiError } from './api-error'
import { apiClient, HEADERS, onStoreAccessDenied } from './client'
import { onSessionExpired, refreshClient } from './session-refresh'

describe('apiClient', () => {
  let api: MockAdapter
  let refresh: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    refresh = new MockAdapter(refreshClient)
    useSessionStore.setState({ accessToken: null, hasSession: false, activeStoreId: null })
  })

  afterEach(() => {
    api.restore()
    refresh.restore()
  })

  it('envia Authorization, X-Store-Id e X-Request-Id em rotas autenticadas', async () => {
    useSessionStore.setState({ accessToken: 'token-a', hasSession: true, activeStoreId: 'loja-1' })
    api.onGet('/produtos').reply(200, [])

    await apiClient.get('/produtos')

    const headers = api.history.get?.[0]?.headers ?? {}
    expect(headers.Authorization).toBe('Bearer token-a')
    expect(headers[HEADERS.storeId]).toBe('loja-1')
    expect(headers[HEADERS.requestId]).toMatch(/^[0-9a-f-]{36}$/)
  })

  it('não envia X-Store-Id em rotas públicas nem quando explicitamente desabilitado', async () => {
    useSessionStore.setState({ accessToken: 'token-a', hasSession: true, activeStoreId: 'loja-1' })
    api.onGet('/public/system/status').reply(200, {})
    api.onGet('/auth/me').reply(200, {})

    await apiClient.get('/public/system/status')
    await apiClient.get('/auth/me', { skipStoreHeader: true })

    expect(api.history.get?.[0]?.headers?.[HEADERS.storeId]).toBeUndefined()
    expect(api.history.get?.[1]?.headers?.[HEADERS.storeId]).toBeUndefined()
  })

  it('converte ProblemDetail em ApiError com código, detalhes e requestId', async () => {
    api.onPost('/vendas').reply(400, {
      status: 400,
      code: 'VALIDATION_ERROR',
      detail: 'Um ou mais campos estão inválidos.',
      details: [{ field: 'quantity', message: 'deve ser maior que 0', code: 'Positive' }],
      requestId: 'req-123456789',
    })

    const error = await apiClient.post('/vendas', {}).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    const apiError = error as ApiError
    expect(apiError.status).toBe(400)
    expect(apiError.code).toBe('VALIDATION_ERROR')
    expect(apiError.message).toBe('Um ou mais campos estão inválidos.')
    expect(apiError.fieldMessage('quantity')).toBe('deve ser maior que 0')
    expect(apiError.requestId).toBe('req-123456789')
  })

  it('renova o token uma única vez para 401 simultâneos e repete as requisições', async () => {
    useSessionStore.setState({ accessToken: 'expirado', hasSession: true })
    const authorize = (token: string | undefined): [number, unknown] =>
      token === 'Bearer novo' ? [200, { ok: true }] : [401, { code: 'UNAUTHORIZED' }]
    api.onGet('/a').reply((config) => authorize(config.headers?.Authorization as string))
    api.onGet('/b').reply((config) => authorize(config.headers?.Authorization as string))
    refresh.onPost('/auth/refresh').reply(200, { accessToken: 'novo' })

    const [a, b] = await Promise.all([apiClient.get('/a'), apiClient.get('/b')])

    expect(a.data).toEqual({ ok: true })
    expect(b.data).toEqual({ ok: true })
    expect(refresh.history.post).toHaveLength(1)
    expect(refresh.history.post?.[0]?.withCredentials).toBe(true)
    expect(useSessionStore.getState().accessToken).toBe('novo')
  })

  it('encerra a sessão e notifica quando a renovação falha', async () => {
    useSessionStore.setState({ accessToken: 'expirado', hasSession: true, activeStoreId: 'loja-1' })
    api.onGet('/a').reply(401, { code: 'UNAUTHORIZED', detail: 'Token expirado' })
    refresh.onPost('/auth/refresh').reply(401, { code: 'UNAUTHORIZED' })
    const listener = vi.fn()
    const unsubscribe = onSessionExpired(listener)

    const error = await apiClient.get('/a').catch((e: unknown) => e)
    unsubscribe()

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(401)
    expect(listener).toHaveBeenCalledTimes(1)
    expect(useSessionStore.getState()).toMatchObject({ accessToken: null, hasSession: false, activeStoreId: null })
  })

  it('não tenta renovar sem sessão ativa ou quando a requisição pede para não renovar', async () => {
    api.onGet('/a').reply(401, { code: 'UNAUTHORIZED' })
    api.onPost('/auth/login').reply(401, { code: 'UNAUTHORIZED' })

    await apiClient.get('/a').catch(() => undefined)
    useSessionStore.setState({ hasSession: true })
    await apiClient.post('/auth/login', {}, { skipAuthRefresh: true }).catch(() => undefined)

    expect(refresh.history.post).toHaveLength(0)
  })

  it('não repete indefinidamente quando o token renovado também é rejeitado', async () => {
    useSessionStore.setState({ accessToken: 'expirado', hasSession: true })
    api.onGet('/a').reply(401, { code: 'UNAUTHORIZED' })
    refresh.onPost('/auth/refresh').reply(200, { accessToken: 'novo' })

    const error = await apiClient.get('/a').catch((e: unknown) => e)

    expect((error as ApiError).status).toBe(401)
    expect(refresh.history.post).toHaveLength(1)
    expect(api.history.get).toHaveLength(2)
  })

  it('não envia Authorization quando a requisição pede (login com token antigo em memória)', async () => {
    useSessionStore.setState({ accessToken: 'antigo', hasSession: true })
    api.onPost('/auth/login').reply(200, {})

    await apiClient.post('/auth/login', {}, { skipAuthHeader: true })

    expect(api.history.post?.[0]?.headers?.Authorization).toBeUndefined()
  })

  it('descarta a loja ativa e notifica quando a API nega acesso à loja', async () => {
    useSessionStore.setState({ accessToken: 'token-a', hasSession: true, activeStoreId: 'loja-removida' })
    api.onGet('/produtos').reply(403, { code: 'STORE_ACCESS_DENIED', detail: 'Acesso à loja negado.' })
    const listener = vi.fn()
    const unsubscribe = onStoreAccessDenied(listener)

    const error = (await apiClient.get('/produtos').catch((e: unknown) => e)) as ApiError
    unsubscribe()

    expect(error.code).toBe('STORE_ACCESS_DENIED')
    expect(useSessionStore.getState().activeStoreId).toBeNull()
    expect(listener).toHaveBeenCalledTimes(1)
  })

  it('reporta falha de rede com código próprio', async () => {
    api.onGet('/a').networkError()

    const error = (await apiClient.get('/a').catch((e: unknown) => e)) as ApiError

    expect(error.code).toBe('NETWORK_ERROR')
    expect(error.status).toBe(0)
  })

  it('reporta timeout com código próprio', async () => {
    api.onGet('/a').timeout()

    const error = (await apiClient.get('/a').catch((e: unknown) => e)) as ApiError

    expect(error.code).toBe('TIMEOUT')
  })
})
