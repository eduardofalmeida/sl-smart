import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient, HEADERS } from '@/lib/api/client'
import { refreshClient } from '@/lib/api/session-refresh'
import { useSessionStore } from '@/stores/session-store'
import { renderRoutes } from '@/test/render'
import { ownerUser, signIn, STORE_A, STORE_B } from '@/test/session'

const TOKEN = { accessToken: 'token-novo', tokenType: 'Bearer', expiresIn: 900, expiresAt: '2026-10-30T20:00:00Z' }

describe('fluxos de autenticação', () => {
  let api: MockAdapter
  let refresh: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    refresh = new MockAdapter(refreshClient)
    api.onGet('/public/system/status').reply(200, { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' })
  })

  afterEach(() => {
    api.restore()
    refresh.restore()
  })

  async function fillLogin(email: string, password: string) {
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('E-mail'), email)
    await user.type(screen.getByLabelText('Senha'), password)
    await user.click(screen.getByRole('button', { name: 'Entrar' }))
    return user
  }

  it('entra e segue para o destino interno solicitado', async () => {
    api.onPost('/auth/login').reply(200, { ...TOKEN, passwordChangeRequired: false })
    api.onGet('/auth/me').reply(200, ownerUser())
    api.onGet('/stores').reply(200, [])
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), `/login?redirect=${encodeURIComponent('/lojas')}`)

    await fillLogin('  ana@adega.test ', 'Senha2026segura')

    await waitFor(() => expect(router.state.location.pathname).toBe('/lojas'))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({ email: 'ana@adega.test', password: 'Senha2026segura' })
    expect(useSessionStore.getState()).toMatchObject({ accessToken: 'token-novo', hasSession: true })
  })

  it('ignora redirecionamento para fora da aplicação', async () => {
    api.onPost('/auth/login').reply(200, { ...TOKEN, passwordChangeRequired: false })
    api.onGet('/auth/me').reply(200, ownerUser())
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), `/login?redirect=${encodeURIComponent('//evil.example')}`)

    await fillLogin('ana@adega.test', 'Senha2026segura')

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  })

  it('exibe a mensagem genérica da API e limpa a senha quando as credenciais são inválidas', async () => {
    api.onPost('/auth/login').reply(401, { code: 'INVALID_CREDENTIALS', detail: 'E-mail ou senha inválidos.' })
    renderRoutes(buildRoutes({ includeDev: false }), '/login')

    await fillLogin('ana@adega.test', 'errada12345')

    expect(await screen.findByText('E-mail ou senha inválidos.')).toBeInTheDocument()
    expect(screen.getByLabelText('Senha')).toHaveValue('')
    expect(refresh.history.post).toHaveLength(0)
  })

  it('valida os campos no cliente antes de chamar a API', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/login')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Informe um e-mail válido.')).toBeInTheDocument()
    expect(screen.getByText('Campo obrigatório.')).toBeInTheDocument()
    expect(api.history.post).toHaveLength(0)
  })

  it('primeiro acesso: exige a troca de senha e depois segue ao destino', async () => {
    api.onPost('/auth/login').reply(200, { ...TOKEN, passwordChangeRequired: true })
    api
      .onGet('/auth/me')
      .replyOnce(200, ownerUser({ passwordChangeRequired: true }))
      .onGet('/auth/me')
      .reply(200, ownerUser())
    api.onPost('/auth/change-password').reply(200, { ...TOKEN, accessToken: 'token-pos-troca', passwordChangeRequired: false })
    api.onGet('/stores').reply(200, [])
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), `/login?redirect=${encodeURIComponent('/lojas')}`)

    const user = await fillLogin('ana@adega.test', 'Provisoria2026x')
    await waitFor(() => expect(router.state.location.pathname).toBe('/change-password'))

    await user.type(await screen.findByLabelText('Senha atual'), 'Provisoria2026x')
    await user.type(screen.getByLabelText('Nova senha'), 'Definitiva2026x')
    await user.type(screen.getByLabelText('Confirme a nova senha'), 'Definitiva2026x')
    await user.click(screen.getByRole('button', { name: 'Salvar nova senha' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/lojas'))
    expect(useSessionStore.getState().accessToken).toBe('token-pos-troca')
  })

  it('troca de senha: valida política e confirmação, e mostra erro do servidor no campo', async () => {
    signIn(api)
    api.onPost('/auth/change-password').reply(422, {
      code: 'BUSINESS_RULE_VIOLATION',
      detail: 'A senha atual está incorreta.',
      details: [{ field: 'currentPassword', message: 'A senha atual está incorreta.' }],
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/change-password')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Senha atual'), 'qualquer')
    await user.type(screen.getByLabelText('Nova senha'), 'semnumeros')
    await user.type(screen.getByLabelText('Confirme a nova senha'), 'diferente')
    await user.click(screen.getByRole('button', { name: 'Salvar nova senha' }))
    expect(await screen.findByText('A senha deve conter letras e números.')).toBeInTheDocument()
    expect(screen.getByText('As senhas não conferem.')).toBeInTheDocument()
    expect(api.history.post).toHaveLength(0)

    await user.clear(screen.getByLabelText('Nova senha'))
    await user.type(screen.getByLabelText('Nova senha'), 'Definitiva2026x')
    await user.clear(screen.getByLabelText('Confirme a nova senha'))
    await user.type(screen.getByLabelText('Confirme a nova senha'), 'Definitiva2026x')
    await user.click(screen.getByRole('button', { name: 'Salvar nova senha' }))

    expect(await screen.findByText('A senha atual está incorreta.')).toBeInTheDocument()
    expect(screen.getByLabelText('Senha atual')).toHaveAttribute('aria-invalid', 'true')
  })

  it('sair revoga a sessão no servidor e volta ao login', async () => {
    signIn(api)
    refresh.onPost('/auth/logout').reply(204)
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), '/')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Menu do usuário Ana Proprietária' }))
    expect(await screen.findByText('Proprietário')).toBeInTheDocument()
    await user.click(await screen.findByRole('menuitem', { name: 'Sair' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(refresh.history.post).toHaveLength(1)
    expect(refresh.history.post?.[0]?.headers?.Authorization).toBeUndefined()
    expect(useSessionStore.getState().hasSession).toBe(false)
  })

  it('a loja escolhida no seletor passa a ser enviada nas requisições', async () => {
    signIn(api)
    api.onGet('/stores').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const user = userEvent.setup()

    await waitFor(() => expect(api.history.get?.some((r) => r.url === '/stores')).toBe(true))
    expect(api.history.get?.find((r) => r.url === '/stores')?.headers?.[HEADERS.storeId]).toBe(STORE_A.id)

    const header = await screen.findByRole('banner')
    await user.click(within(header).getByRole('combobox', { name: 'Loja ativa' }))
    await user.click(await screen.findByRole('option', { name: STORE_B.name }))

    expect(useSessionStore.getState().activeStoreId).toBe(STORE_B.id)
    await waitFor(() =>
      expect(api.history.get?.filter((r) => r.url === '/stores').at(-1)?.headers?.[HEADERS.storeId]).toBe(STORE_B.id),
    )
  })

  it('substitui uma loja ativa que o usuário não acessa mais pela primeira loja permitida', async () => {
    signIn(api, ownerUser({ stores: [STORE_B] }))
    useSessionStore.setState({ activeStoreId: 'loja-que-nao-existe-mais' })
    renderRoutes(buildRoutes({ includeDev: false }), '/')

    await waitFor(() => expect(useSessionStore.getState().activeStoreId).toBe(STORE_B.id))
  })
})
