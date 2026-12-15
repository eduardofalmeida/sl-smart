import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { useSessionStore } from '@/stores/session-store'
import { refreshAccessToken, refreshClient, revokeSession } from './session-refresh'

describe('session-refresh', () => {
  let refresh: MockAdapter

  beforeEach(() => {
    refresh = new MockAdapter(refreshClient)
    useSessionStore.setState({ accessToken: 'atual', hasSession: true, activeStoreId: 'loja-1' })
  })

  afterEach(() => refresh.restore())

  it('repete uma vez quando outra aba acabou de rotacionar o refresh token (409)', async () => {
    refresh
      .onPost('/auth/refresh')
      .replyOnce(409, { code: 'REFRESH_TOKEN_ROTATED' })
      .onPost('/auth/refresh')
      .replyOnce(200, { accessToken: 'novo' })

    await expect(refreshAccessToken()).resolves.toBe('novo')

    expect(refresh.history.post).toHaveLength(2)
    expect(useSessionStore.getState().accessToken).toBe('novo')
  })

  it('não repete conflitos de outra natureza e encerra a sessão local', async () => {
    refresh.onPost('/auth/refresh').reply(409, { code: 'CONCURRENT_MODIFICATION' })

    await expect(refreshAccessToken()).rejects.toBeDefined()

    expect(refresh.history.post).toHaveLength(1)
    expect(useSessionStore.getState().hasSession).toBe(false)
  })

  it('rejeita resposta de renovação sem access token', async () => {
    refresh.onPost('/auth/refresh').reply(200, {})

    await expect(refreshAccessToken()).rejects.toThrow('Resposta de renovação sem access token')
    expect(useSessionStore.getState().accessToken).toBeNull()
  })

  it('logout revoga pelo cookie, sem enviar Authorization, e limpa a sessão local', async () => {
    refresh.onPost('/auth/logout').reply(204)

    await revokeSession()

    const request = refresh.history.post?.[0]
    expect(request?.withCredentials).toBe(true)
    expect(request?.headers?.Authorization).toBeUndefined()
    expect(useSessionStore.getState()).toMatchObject({ accessToken: null, hasSession: false, activeStoreId: null })
  })

  it('limpa a sessão local mesmo se o servidor estiver indisponível no logout', async () => {
    refresh.onPost('/auth/logout').networkError()

    await expect(revokeSession()).rejects.toBeDefined()

    expect(useSessionStore.getState().hasSession).toBe(false)
  })
})
