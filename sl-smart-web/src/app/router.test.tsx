import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { apiClient } from '@/lib/api/client'
import { refreshClient } from '@/lib/api/session-refresh'
import { useSessionStore } from '@/stores/session-store'
import { useUiStore } from '@/stores/ui-store'
import { renderRoutes } from '@/test/render'
import { cashierUser, ownerUser, platformAdminUser, signIn } from '@/test/session'
import { buildRoutes } from './router'

const STATUS = { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' }

describe('proteção de rotas', () => {
  let api: MockAdapter
  let refresh: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    refresh = new MockAdapter(refreshClient)
    api.onGet('/public/system/status').reply(200, STATUS)
    useUiStore.setState({ openNavGroups: [], sidebarCollapsed: false, mobileNavOpen: false, commandPaletteOpen: false })
  })

  afterEach(() => {
    api.restore()
    refresh.restore()
  })

  it('sem sessão, redireciona ao login preservando o destino', async () => {
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), '/usuarios?page=2')

    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
    expect(router.state.location.search).toBe(`?redirect=${encodeURIComponent('/usuarios?page=2')}`)
  })

  it('ao recarregar a página, renova o access token pelo cookie antes de carregar o perfil', async () => {
    useSessionStore.setState({ hasSession: true, accessToken: null })
    refresh.onPost('/auth/refresh').reply(200, { accessToken: 'renovado' })
    api.onGet('/auth/me').reply((config) =>
      config.headers?.Authorization === 'Bearer renovado' ? [200, ownerUser()] : [401, { code: 'SESSION_EXPIRED' }],
    )

    renderRoutes(buildRoutes({ includeDev: false }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Painel' })).toBeInTheDocument()
    expect(useSessionStore.getState().accessToken).toBe('renovado')
  })

  it('quando a renovação falha, encerra a sessão local e vai ao login', async () => {
    useSessionStore.setState({ hasSession: true, accessToken: null })
    refresh.onPost('/auth/refresh').reply(401, { code: 'SESSION_EXPIRED' })

    const { router } = renderRoutes(buildRoutes({ includeDev: false }), '/lojas')

    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(useSessionStore.getState().hasSession).toBe(false)
  })

  it('exibe somente os menus permitidos e bloqueia telas sem permissão', async () => {
    signIn(api, cashierUser())

    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')

    expect(await screen.findByRole('heading', { name: 'Acesso não permitido' })).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    const ui = userEvent.setup()
    expect(within(nav).getByRole('link', { name: 'Início' })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'Produtos' })).not.toBeInTheDocument()
    await ui.click(within(nav).getByRole('button', { name: 'Catálogo' }))
    expect(within(nav).getByRole('link', { name: 'Produtos' })).toBeInTheDocument()
    for (const hidden of ['Usuários', 'Lojas', 'Empresa', 'Auditoria', 'Empresas', 'Preços', 'Promoções']) {
      expect(within(nav).queryByRole('link', { name: hidden })).not.toBeInTheDocument()
    }
  })

  it('o proprietário vê a gestão da empresa, mas não a área da plataforma', async () => {
    signIn(api, ownerUser())

    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/empresas')

    expect(await screen.findByRole('heading', { name: 'Acesso não permitido' })).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    const ui = userEvent.setup()
    expect(within(nav).queryByRole('link', { name: 'Empresas' })).not.toBeInTheDocument()
    await ui.click(within(nav).getByRole('button', { name: 'Configuração' }))
    for (const visible of ['Empresa', 'Lojas', 'Usuários', 'Auditoria']) {
      expect(within(nav).getByRole('link', { name: visible })).toBeInTheDocument()
    }
    await ui.click(within(nav).getByRole('button', { name: 'Catálogo' }))
    for (const visible of ['Produtos', 'Preços', 'Promoções', 'Empresa']) {
      expect(within(nav).getByRole('link', { name: visible })).toBeInTheDocument()
    }
    expect(useUiStore.getState().openNavGroups).toEqual(expect.arrayContaining(['settings', 'catalog']))
  })

  it('o administrador da plataforma vê apenas a área da plataforma', async () => {
    signIn(api, platformAdminUser())

    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')

    expect(await screen.findByRole('heading', { name: 'Acesso não permitido' })).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    const ui = userEvent.setup()
    expect(within(nav).queryByRole('link', { name: 'Início' })).not.toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'Empresas' })).not.toBeInTheDocument()
    await ui.click(within(nav).getByRole('button', { name: 'Plataforma' }))
    expect(within(nav).getByRole('link', { name: 'Painel' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Empresas' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Planos' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Auditoria' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Administradores' })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'Usuários' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('banner')).getByText('Plataforma')).toBeInTheDocument()
  })

  it('com troca de senha obrigatória, qualquer rota leva à troca de senha', async () => {
    signIn(api, ownerUser({ passwordChangeRequired: true }))

    const { router } = renderRoutes(buildRoutes({ includeDev: false }), '/lojas')

    expect(await screen.findByRole('heading', { level: 1, name: 'Trocar senha' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/change-password')
    expect(screen.getByText('Por segurança, defina uma nova senha antes de continuar.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Cancelar' })).not.toBeInTheDocument()
  })
})

describe('rotas da aplicação', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/dashboard').reply(200, {
      from: '2026-10-01T00:00:00Z',
      to: '2026-10-02T00:00:00Z',
      sales: { revenue: '0', count: 0, averageTicket: '0', byPayment: [], byChannel: [], byHour: [] },
      topProducts: [],
      stock: { lowStock: 0, stockouts: 0, inventoryValue: '0', losses: '0' },
      finance: { openReceivables: '0', openPayables: '0', projectedBalance: '0', estimatedProfit: '0' },
      operations: { occupiedTables: 0, openTabs: 0, openDeliveries: 0, openCashSessions: 0 },
      team: [],
    })
    api.onGet('/stores').reply(200, [])
    useUiStore.setState({ commandPaletteOpen: false, mobileNavOpen: false, sidebarCollapsed: false, theme: 'light', openNavGroups: [] })
  })

  afterEach(() => api.restore())

  it('exibe o início com status real retornado pela API', async () => {
    signIn(api, cashierUser())
    api.onGet('/public/system/status').reply(200, {
      application: 'SL Smart API',
      version: '0.1.0-SNAPSHOT',
      serverTime: '2026-10-30T19:00:00Z',
    })

    renderRoutes(buildRoutes({ includeDev: false }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Início' })).toBeInTheDocument()
    expect(await screen.findByText('0.1.0-SNAPSHOT')).toBeInTheDocument()
    expect(screen.getAllByText('API online').length).toBeGreaterThan(0)
  })

  it('exibe erro e permite tentar novamente quando a API está indisponível', async () => {
    signIn(api, cashierUser())
    api.onGet('/public/system/status').networkError()

    renderRoutes(buildRoutes({ includeDev: false }))

    const alert = await screen.findByRole('alert')
    expect(within(alert).getByText('Não foi possível conectar ao servidor. Verifique sua conexão.')).toBeInTheDocument()

    api.reset()
    signIn(api)
    api.onGet('/public/system/status').reply(200, {
      application: 'SL Smart API',
      version: '9.9.9',
      serverTime: '2026-10-30T19:00:00Z',
    })
    await userEvent.click(within(alert).getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByText('9.9.9')).toBeInTheDocument()
  })

  it('exibe página 404 para rotas inexistentes', async () => {
    api.onGet('/public/system/status').reply(200, { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' })

    renderRoutes(buildRoutes({ includeDev: false }), '/rota/que/nao/existe')

    expect(await screen.findByText('Página não encontrada')).toBeInTheDocument()
  })

  it('não registra a vitrine do Design System fora do desenvolvimento', async () => {
    api.onGet('/public/system/status').reply(200, { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' })

    renderRoutes(buildRoutes({ includeDev: false }), '/design-system')

    expect(await screen.findByText('Página não encontrada')).toBeInTheDocument()
  })

  it('abre a busca global com Ctrl+K e navega pelo teclado', async () => {
    api.onGet('/public/system/status').reply(200, { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' })
    const user = userEvent.setup()
    const { router } = renderRoutes(buildRoutes({ includeDev: true }), '/rota-inexistente')

    await user.keyboard('{Control>}k{/Control}')
    const input = await screen.findByRole('combobox', { name: 'Buscar telas e ações…' })
    await user.type(input, 'inicio')
    expect(screen.getAllByRole('option')).toHaveLength(1)
    await user.keyboard('{Enter}')

    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
    expect(screen.queryByRole('combobox', { name: 'Buscar telas e ações…' })).not.toBeInTheDocument()
  })

  it('recolhe e expande o menu lateral preservando a preferência', async () => {
    api.onGet('/public/system/status').reply(200, { application: 'x', version: '1', serverTime: '2026-10-30T19:00:00Z' })
    const user = userEvent.setup()
    renderRoutes(buildRoutes({ includeDev: false }))

    await user.click(await screen.findByRole('button', { name: 'Recolher menu lateral' }))

    expect(useUiStore.getState().sidebarCollapsed).toBe(true)
    expect(screen.getByRole('button', { name: 'Expandir menu lateral' })).toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem('slsmart-ui') ?? '{}').state.sidebarCollapsed).toBe(true)

    await user.click(screen.getByRole('button', { name: 'Catálogo' }))
    expect(await screen.findByRole('link', { name: 'Produtos' })).toBeInTheDocument()
    expect(useUiStore.getState().sidebarCollapsed).toBe(true)
  })
})
