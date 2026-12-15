import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { platformAdminUser, signIn } from '@/test/session'

describe('planos da plataforma', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api, platformAdminUser())
    api.onGet('/platform/plans').reply(200, [
      {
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
    ])
    api.onGet('/platform/subscriptions').reply(200, [
      {
        id: 'sub-1',
        tenantId: 't-1',
        tenantName: 'Adega Centro',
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
    api.onGet('/platform/metrics').reply(200, {
      mrr: '99.00',
      activeSubscriptions: 0,
      trialSubscriptions: 1,
      pastDueSubscriptions: 0,
      companies: 1,
    })
    api.onGet('/platform/subscriptions/sub-1/payments').reply(200, [])
  })

  afterEach(() => api.restore())

  it('mostra MRR e registra pagamento da assinatura depois da confirmação', async () => {
    api.onPost('/platform/subscriptions/sub-1/payments').reply(200, { id: 'pay-1', status: 'PAID' })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/planos')
    expect(await screen.findByRole('heading', { name: 'Planos e assinaturas' })).toBeInTheDocument()
    expect(await screen.findByText('MRR')).toBeInTheDocument()
    expect(await screen.findByRole('row', { name: /Basic/ })).toBeInTheDocument()
    const ui = userEvent.setup()
    await ui.click(screen.getByRole('tab', { name: 'Assinaturas' }))
    await ui.click(await screen.findByRole('row', { name: /Adega Centro/ }))
    await ui.click(await screen.findByRole('button', { name: 'Registrar pagamento' }))
    expect(api.history.post.some((item) => item.url === '/platform/subscriptions/sub-1/payments')).toBe(false)
    const dialog = await screen.findByRole('alertdialog', { name: 'Registrar pagamento' })
    await ui.click(within(dialog).getByRole('button', { name: 'Registrar pagamento' }))
    await waitFor(() => {
      const post = api.history.post.find((item) => item.url === '/platform/subscriptions/sub-1/payments')
      expect(JSON.parse(post?.data as string)).toEqual({ amount: '99.00', paid: true, reference: 'MANUAL' })
    })
  })

  it('não troca o plano ao mudar o seletor; confirma antes', async () => {
    api.onPost('/platform/subscriptions/sub-1/change-plan').reply(200, { id: 'sub-1', status: 'TRIAL' })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/planos')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('tab', { name: 'Assinaturas' }))
    await ui.click(await screen.findByRole('row', { name: /Adega Centro/ }))
    await ui.selectOptions(screen.getByRole('combobox', { name: 'Ciclo' }), 'YEARLY')
    expect(api.history.post.some((item) => item.url === '/platform/subscriptions/sub-1/change-plan')).toBe(false)
    await ui.click(screen.getByRole('button', { name: 'Trocar plano' }))
    const dialog = await screen.findByRole('alertdialog', { name: 'Trocar plano' })
    await ui.click(within(dialog).getByRole('button', { name: 'Trocar plano' }))
    await waitFor(() => {
      const post = api.history.post.find((item) => item.url === '/platform/subscriptions/sub-1/change-plan')
      expect(JSON.parse(post?.data as string)).toEqual({ planId: 'plan-1', billingCycle: 'YEARLY' })
    })
  })

  it('cadastra um plano pelo formulário', async () => {
    api.onPost('/platform/plans').reply(201, { id: 'plan-2' })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/planos')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Novo plano' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo plano' })
    await ui.type(within(sheet).getByLabelText('Código'), 'PROMO')
    await ui.type(within(sheet).getByLabelText('Nome'), 'Promo')
    await ui.type(within(sheet).getByLabelText('Preço mensal'), '49.00')
    await ui.type(within(sheet).getByLabelText('Preço anual'), '490.00')
    await ui.clear(within(sheet).getByLabelText('Lojas'))
    await ui.type(within(sheet).getByLabelText('Lojas'), '2')
    await ui.clear(within(sheet).getByLabelText('Usuários'))
    await ui.type(within(sheet).getByLabelText('Usuários'), '10')
    await ui.click(within(sheet).getByRole('button', { name: 'Cadastrar plano' }))
    await waitFor(() =>
      expect(JSON.parse(api.history.post.find((item) => item.url === '/platform/plans')?.data as string)).toMatchObject({
        code: 'PROMO',
        name: 'Promo',
        monthlyPrice: '49.00',
        yearlyPrice: '490.00',
        maxStores: 2,
        maxUsers: 10,
        deliveryEnabled: false,
        whatsappEnabled: false,
        financeEnabled: false,
        advancedReports: false,
        active: true,
      }),
    )
  })
})
