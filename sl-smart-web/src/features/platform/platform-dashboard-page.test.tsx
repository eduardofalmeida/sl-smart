import { screen, within } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { ownerUser, platformAdminUser, signIn } from '@/test/session'

const SUBSCRIPTION = {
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
}

describe('painel da plataforma', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api, platformAdminUser())
    api.onGet('/platform/metrics').reply(200, {
      mrr: '99.00',
      activeSubscriptions: 0,
      trialSubscriptions: 1,
      pastDueSubscriptions: 0,
      companies: 1,
    })
    api.onGet('/platform/subscriptions').reply(200, [SUBSCRIPTION])
  })

  afterEach(() => api.restore())

  it('abre o painel no lugar do início e mostra os números da API', async () => {
    const { router } = renderRoutes(buildRoutes({ includeDev: false }), '/')
    expect(await screen.findByRole('heading', { name: 'Painel' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/plataforma')
    expect(await screen.findByText('MRR')).toBeInTheDocument()
    expect(screen.getAllByText('Em teste').length).toBeGreaterThan(0)
    expect(screen.getByRole('link', { name: /Adega Centro/ })).toHaveAttribute('href', '/plataforma/empresas/t-1')
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    expect(within(nav).queryByRole('link', { name: 'Início' })).not.toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Painel' })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'Usuários' })).not.toBeInTheDocument()
  })

  it('o proprietário não entra no painel da plataforma', async () => {
    signIn(api, ownerUser())
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma')
    expect(await screen.findByRole('heading', { name: 'Acesso não permitido' })).toBeInTheDocument()
  })
})
