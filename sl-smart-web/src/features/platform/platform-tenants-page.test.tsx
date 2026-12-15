import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient, HEADERS } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { platformAdminUser, signIn } from '@/test/session'

const COMPANY = {
  id: 't-1',
  legalName: 'Adega Boa Vista LTDA',
  tradeName: 'Adega Boa Vista',
  document: '11222333000181',
  timezone: 'America/Sao_Paulo',
  locale: 'pt-BR',
  currency: 'BRL',
  status: 'ACTIVE',
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 0,
}

describe('área da plataforma', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api, platformAdminUser())
    api.onGet('/platform/tenants').reply(200, { content: [COMPANY], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    api.onGet('/platform/subscriptions').reply(200, [])
  })

  afterEach(() => api.restore())

  it('lista empresas sem enviar loja ativa e pesquisa pelo termo informado', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/empresas')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Adega Boa Vista/ })
    expect(within(row).getByText('11.222.333/0001-81')).toBeInTheDocument()
    expect(api.history.get?.find((r) => r.url === '/platform/tenants')?.headers?.[HEADERS.storeId]).toBeUndefined()

    await ui.type(screen.getByRole('searchbox', { name: 'Buscar por nome ou CNPJ' }), 'boa')
    await waitFor(() =>
      expect(api.history.get?.filter((r) => r.url === '/platform/tenants').at(-1)?.params).toMatchObject({ search: 'boa' }),
    )
  })

  it('cadastra empresa, loja e proprietário em uma operação e associa erros aos campos', async () => {
    api.onPost('/platform/tenants').replyOnce(422, {
      code: 'VALIDATION_ERROR',
      detail: 'Um ou mais campos estão inválidos.',
      details: [{ field: 'company.document', message: 'CNPJ inválido.' }],
    })
    api.onPost('/platform/tenants').reply(201, { company: COMPANY, storeId: 's-1', ownerId: 'u-1' })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/empresas')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Nova empresa' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova empresa' })
    const company = within(within(sheet).getByRole('group', { name: 'Empresa' }))
    const store = within(within(sheet).getByRole('group', { name: 'Primeira loja' }))
    const owner = within(within(sheet).getByRole('group', { name: 'Proprietário' }))

    await ui.type(company.getByLabelText('Razão social'), 'Adega Boa Vista LTDA')
    await ui.type(company.getByLabelText('Nome fantasia'), 'Adega Boa Vista')
    await ui.type(company.getByLabelText('CNPJ'), '11.222.333/0001-80')
    await ui.type(store.getByLabelText('Nome'), 'Matriz')
    await ui.click(store.getByRole('combobox', { name: 'Tipo' }))
    await ui.click(await screen.findByRole('option', { name: 'Adega' }))
    await ui.type(owner.getByLabelText('Nome completo'), 'Ana Proprietária')
    await ui.type(owner.getByLabelText('E-mail'), 'ana@adega.test')
    await ui.type(owner.getByLabelText('Senha provisória'), 'Provisoria2026x')
    await ui.click(within(sheet).getByRole('button', { name: 'Cadastrar empresa' }))

    expect(await company.findByText('CNPJ inválido.')).toBeInTheDocument()
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({
      company: {
        legalName: 'Adega Boa Vista LTDA',
        tradeName: 'Adega Boa Vista',
        document: '11.222.333/0001-80',
        timezone: 'America/Sao_Paulo',
      },
      store: { name: 'Matriz', type: 'ADEGA' },
      owner: { fullName: 'Ana Proprietária', email: 'ana@adega.test', password: 'Provisoria2026x' },
    })

    await ui.clear(company.getByLabelText('CNPJ'))
    await ui.type(company.getByLabelText('CNPJ'), '11222333000181')
    await ui.click(within(sheet).getByRole('button', { name: 'Cadastrar empresa' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Nova empresa' })).not.toBeInTheDocument())
  })

  it('abre a ficha com o cadastro e o plano já retornados', async () => {
    api.resetHandlers()
    signIn(api, platformAdminUser())
    api.onGet('/platform/tenants').reply(200, { content: [COMPANY], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    api.onGet('/platform/tenants/t-1').reply(200, { ...COMPANY, email: 'contato@adega.test' })
    api.onGet('/platform/tenants/t-1/stores').reply(200, [
      { id: 's-1', name: 'Loja Centro', type: 'ADEGA', active: true, createdAt: '2026-10-01T10:00:00Z' },
    ])
    api.onGet('/platform/tenants/t-1/users').reply(200, [
      {
        id: 'u-1',
        fullName: 'Ana Proprietária',
        email: 'ana@adega.test',
        status: 'ACTIVE',
        roles: ['OWNER'],
        lastLoginAt: '2026-10-02T12:00:00Z',
      },
    ])
    api.onGet('/platform/tenants/t-1/usage').reply(200, {
      activeStores: 1,
      maxStores: 1,
      activeUsers: 1,
      maxUsers: 5,
      subscriptionStatus: 'TRIAL',
    })
    api.onGet('/platform/tenants/t-1/history').reply(200, {
      content: [
        { id: 'h-1', createdAt: '2026-10-01T10:00:00Z', action: 'TENANT_CREATED', actorType: 'PLATFORM_ADMIN' },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
    })
    api.onGet('/platform/subscriptions').reply(200, [
      {
        id: 'sub-1',
        tenantId: 't-1',
        tenantName: 'Adega Boa Vista',
        plan: {
          id: 'plan-1',
          code: 'BASIC',
          name: 'Basic',
          monthlyPrice: '99.00',
          yearlyPrice: '990.00',
          maxStores: 1,
          maxUsers: 5,
          deliveryEnabled: false,
          whatsappEnabled: false,
          financeEnabled: false,
          advancedReports: false,
          active: true,
          createdAt: '2026-10-30T15:00:00Z',
          version: 0,
        },
        status: 'TRIAL',
        billingCycle: 'MONTHLY',
        currentPeriodStart: '2026-10-30T15:00:00Z',
        currentPeriodEnd: '2026-11-13T15:00:00Z',
        createdAt: '2026-10-30T15:00:00Z',
        version: 0,
      },
    ])
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/empresas')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('row', { name: /Adega Boa Vista/ }))
    expect(await screen.findByText('Loja Centro')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Adega Boa Vista' })).toBeInTheDocument()
    expect(screen.getByText('Basic · BASIC')).toBeInTheDocument()
    expect(screen.getByText('contato@adega.test')).toBeInTheDocument()
    expect(screen.getByText('Ana Proprietária')).toBeInTheDocument()
    expect(screen.getAllByText('Teto de 1').length).toBeGreaterThan(0)
    expect(screen.getByText('Empresa cadastrada')).toBeInTheDocument()
    expect(api.history.get?.some((item) => item.url === '/platform/tenants/t-1')).toBe(true)
  })
})
