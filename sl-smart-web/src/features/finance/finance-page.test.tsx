import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

describe('tela financeira', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/finance/receivables').reply(200, page([{
      id: 'ar-1',
      customerId: 'cus-1',
      categoryId: 'cat-1',
      description: 'Fiado venda V-1',
      amount: '30.00',
      paidAmount: '0.00',
      dueDate: '2026-11-15',
      status: 'OPEN',
      createdAt: '2026-10-30T15:00:00Z',
      version: 1,
    }]))
    api.onGet('/finance/categories').reply(200, [{ id: 'cat-1', code: 'VENDAS', name: 'Vendas', kind: 'INCOME', active: true, version: 1 }])
    api.onGet('/finance/cost-centers').reply(200, [{ id: 'cc-1', code: 'OPERACAO', name: 'Operação', active: true, version: 1 }])
    api.onGet('/finance/settings').reply(200, { commissionPercent: '0.00' })
    api.onGet('/customers').reply(200, page([]))
    api.onGet('/finance/reading').reply(200, {
      position: {
        openReceivables: '30.00',
        openPayables: '0.00',
        overdueReceivables: '0.00',
        overduePayables: '0.00',
        receivableAging: [
          { key: 'OVERDUE', amount: '0.00', count: 0 },
          { key: 'DUE_7', amount: '30.00', count: 1 },
          { key: 'DUE_30', amount: '0.00', count: 0 },
          { key: 'LATER', amount: '0.00', count: 0 },
        ],
        payableAging: [
          { key: 'OVERDUE', amount: '0.00', count: 0 },
          { key: 'DUE_7', amount: '0.00', count: 0 },
          { key: 'DUE_30', amount: '0.00', count: 0 },
          { key: 'LATER', amount: '0.00', count: 0 },
        ],
      },
      dre: { from: '2026-11-01T00:00:00Z', to: '2026-11-04T00:00:00Z', revenue: '0.00', cogs: '0.00', expenses: '0.00', profit: '0.00', commissions: '0.00' },
      flow: { saleInflows: '0.00', receivableInflows: '0.00', payableOutflows: '0.00', commissionOutflows: '0.00', inflows: '0.00', outflows: '0.00', net: '0.00' },
      settledByCategory: [],
      openReceivablesByCustomer: [{ id: 'cus-1', name: 'Maria', amount: '30.00' }],
      movements: [],
      movementsTruncated: false,
    })
    api.onGet('/finance/dre').reply(200, { from: '2026-10-01T00:00:00Z', to: '2026-11-01T00:00:00Z', revenue: '0.00', cogs: '0.00', expenses: '0.00', profit: '0.00', commissions: '0.00' })
    api.onGet('/finance/cash-flow').reply(200, { from: '2026-10-01T00:00:00Z', to: '2026-11-01T00:00:00Z', inflows: '0.00', outflows: '0.00', net: '0.00' })
  })

  afterEach(() => api.restore())

  it('lista conta a receber e baixa', async () => {
    api.onPost('/finance/receivables/ar-1/settle').reply(200, {
      id: 'ar-1',
      customerId: 'cus-1',
      categoryId: 'cat-1',
      description: 'Fiado venda V-1',
      amount: '30.00',
      paidAmount: '30.00',
      dueDate: '2026-11-15',
      status: 'SETTLED',
      createdAt: '2026-10-30T15:00:00Z',
      version: 2,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/financeiro')
    const ui = userEvent.setup()

    expect(await screen.findByRole('row', { name: /Fiado venda V-1/ })).toBeInTheDocument()
    expect(screen.getByText('Maria')).toBeInTheDocument()
    expect(screen.getAllByText('Líquido do período').length).toBeGreaterThan(0)
    await ui.click(screen.getByRole('button', { name: 'Baixar' }))
    const dialog = await screen.findByRole('alertdialog')
    await ui.click(within(dialog).getByRole('button', { name: 'Baixar' }))
    await waitFor(() => expect(api.history.post.some((item) => item.url === '/finance/receivables/ar-1/settle')).toBe(true))
  })
})
