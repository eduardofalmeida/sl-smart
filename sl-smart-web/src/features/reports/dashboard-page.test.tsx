import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('dashboard gerencial', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/dashboard').reply(200, {
      from: '2026-10-01T00:00:00Z',
      to: '2026-11-01T00:00:00Z',
      sales: {
        revenue: '200.00',
        count: 4,
        averageTicket: '50.00',
        byPayment: [{ name: 'PIX', amount: '80.00', count: 2 }],
        byChannel: [{ name: 'PDV', amount: '200.00', count: 4 }],
        byHour: [{ hour: 18, amount: '50.00', count: 1 }],
      },
      topProducts: [{ name: 'Vinho Tinto', amount: '90.00', count: 3 }],
      stock: { lowStock: 2, stockouts: 1, inventoryValue: '1500.00', losses: '12.00' },
      finance: { openReceivables: '30.00', openPayables: '10.00', projectedBalance: '105.00', estimatedProfit: '140.00' },
      operations: { occupiedTables: 3, openTabs: 4, openDeliveries: 2, openCashSessions: 1 },
      team: [{ operatorId: 'op-1', operatorName: 'Ana', sales: '200.00', cancellations: 1, discounts: '5.00' }],
    })
    api.onGet('/stores').reply(200, [])
  })

  afterEach(() => api.restore())

  it('abre no dashboard e mostra o período, a equipe e os canais', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/')
    expect(await screen.findByRole('heading', { name: 'Painel' })).toBeInTheDocument()
    expect(await screen.findByText('Vinho Tinto')).toBeInTheDocument()
    expect(screen.getByText('Ana')).toBeInTheDocument()
    expect(screen.getByText('PIX')).toBeInTheDocument()
    expect(screen.getByText('18h')).toBeInTheDocument()
    expect(screen.getByText('3 lançamento(s)')).toBeInTheDocument()
    expect(screen.getAllByText('R$ 200,00').length).toBeGreaterThan(0)

    const period = screen.getByRole('region', { name: 'Resultado do período' })
    expect(within(period).getByText('Faturamento')).toBeInTheDocument()
    expect(within(period).queryByText('Lucro estimado')).not.toBeInTheDocument()

    const finance = screen.getByRole('region', { name: 'Financeiro' })
    expect(within(finance).queryByText('Lucro estimado')).not.toBeInTheDocument()
    expect(within(finance).getByText('Fluxo do período + em aberto')).toBeInTheDocument()
    expect(within(finance).getByRole('link', { name: 'Abrir financeiro' })).toHaveAttribute('href', '/financeiro')
    expect(within(finance).queryByText('Valor em estoque')).not.toBeInTheDocument()

    const stock = screen.getByRole('region', { name: 'Estoque' })
    expect(within(stock).getByText('Valor em estoque')).toBeInTheDocument()
    expect(within(stock).getByText('R$ 1.500,00')).toBeInTheDocument()
    const alert = within(stock).getByRole('alert')
    expect(within(alert).getByText('1 ruptura(s)')).toBeInTheDocument()
    expect(within(alert).getByText('2 item(ns) no estoque mínimo')).toBeInTheDocument()
    expect(within(alert).getByText('Perdas de R$ 12,00 no período')).toBeInTheDocument()
    expect(within(alert).getByRole('link', { name: 'Ver saldos' })).toHaveAttribute('href', '/estoque')

    expect(screen.getByRole('columnheader', { name: 'Faturamento' })).toBeInTheDocument()
    expect(screen.getByText('Soma por hora do dia no período.')).toBeInTheDocument()

    const ui = userEvent.setup()
    await ui.click(screen.getByLabelText('Todas as lojas'))
    expect(api.history.get.some((item) => item.url?.includes('/dashboard') && item.params?.allStores === true)).toBe(true)
  })

  it('abre o painel quando a API devolve valores monetários como número', async () => {
    api.reset()
    signIn(api)
    api.onGet('/dashboard').reply(200, {
      from: '2026-10-01T00:00:00Z',
      to: '2026-11-01T00:00:00Z',
      sales: {
        revenue: 200,
        count: 4,
        averageTicket: 50,
        byPayment: [{ name: 'PIX', amount: 80, count: 2 }],
        byChannel: [{ name: 'PDV', amount: 200, count: 4 }],
        byHour: [{ hour: 18, amount: 50, count: 1 }],
      },
      topProducts: [{ name: 'Vinho Tinto', amount: 90, count: 3 }],
      stock: { lowStock: 0, stockouts: 0, inventoryValue: 1500, losses: 12 },
      finance: { openReceivables: 30, openPayables: 10, projectedBalance: 105, estimatedProfit: 140 },
      operations: { occupiedTables: 0, openTabs: 0, openDeliveries: 0, openCashSessions: 0 },
      team: [{ operatorId: 'op-1', operatorName: 'Ana', sales: 200, cancellations: 0, discounts: 5 }],
    })
    api.onGet('/stores').reply(200, [])

    renderRoutes(buildRoutes({ includeDev: false }), '/')

    expect(await screen.findByRole('heading', { name: 'Painel' })).toBeInTheDocument()
    expect(await screen.findByText('Perdas de R$ 12,00 no período')).toBeInTheDocument()
    expect(screen.getAllByText('R$ 200,00').length).toBeGreaterThan(0)
  })

  it('não alerta estoque quando não há ruptura, mínimo nem perda', async () => {
    api.reset()
    signIn(api)
    api.onGet('/dashboard').reply(200, {
      from: '2026-10-01T00:00:00Z',
      to: '2026-11-01T00:00:00Z',
      sales: {
        revenue: '0.00',
        count: 0,
        averageTicket: '0.00',
        byPayment: [],
        byChannel: [],
        byHour: [],
      },
      topProducts: [],
      stock: { lowStock: 0, stockouts: 0, inventoryValue: '0.00', losses: '0.00' },
      finance: { openReceivables: '0.00', openPayables: '0.00', projectedBalance: '0.00', estimatedProfit: '0.00' },
      operations: { occupiedTables: 0, openTabs: 0, openDeliveries: 0, openCashSessions: 0 },
      team: [],
    })
    api.onGet('/stores').reply(200, [])

    renderRoutes(buildRoutes({ includeDev: false }), '/')

    const stock = await screen.findByRole('region', { name: 'Estoque' })
    expect(within(stock).getByText('Sem ruptura ou item no mínimo. Nenhuma perda no período.')).toBeInTheDocument()
    expect(within(stock).queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByText('Nenhum produto no período')).toBeInTheDocument()
    expect(screen.getByText('Nenhum pagamento confirmado no período')).toBeInTheDocument()
    expect(screen.getByText('Nenhuma movimentação de equipe no período')).toBeInTheDocument()
  })
})
