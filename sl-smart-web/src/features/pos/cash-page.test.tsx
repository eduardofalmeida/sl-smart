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

describe('caixa', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/cash/sessions/current').reply(200, null)
    api.onGet('/cash/registers').reply(200, [{ id: 'reg-1', storeId: 's', name: 'PDV 1', active: true, version: 0 }])
    api.onGet('/cash/sessions').reply(200, page([]))
    api.onGet('/payment-methods').reply(200, [
      { id: 'pm-1', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0 },
    ])
  })

  afterEach(() => api.restore())

  it('mostra ausência de turno e permite abrir o caixa', async () => {
    api.onPost('/cash/sessions').reply(201, {
      id: 'sess-1',
      registerId: 'reg-1',
      registerName: 'PDV 1',
      status: 'OPEN',
      openingFund: '50.00',
      openedAt: '2026-10-30T12:00:00Z',
      movements: [],
      version: 0,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/caixa')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Caixa' })).toBeInTheDocument()
    expect(screen.getByText('Nenhum caixa aberto nesta loja para você.')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Abrir caixa' }))
    const dialog = await screen.findByRole('dialog', { name: 'Abrir caixa' })
    await ui.click(within(dialog).getByRole('button', { name: 'Abrir caixa' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/cash/sessions')).toBe(true))
  })

  it('permite alterar e desativar terminal', async () => {
    api.onPut('/cash/registers/reg-1').reply(200, {
      id: 'reg-1', storeId: 's', name: 'Balcão', active: true, version: 1,
    })
    api.onPost('/cash/registers/reg-1/deactivate').reply(200, {
      id: 'reg-1', storeId: 's', name: 'Balcão', active: false, version: 2,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/caixa')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('tab', { name: 'Terminais' }))
    expect(await screen.findByText('PDV 1')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Editar' }))
    const dialog = await screen.findByRole('dialog', { name: 'Editar terminal' })
    await ui.clear(within(dialog).getByLabelText('Nome do terminal'))
    await ui.type(within(dialog).getByLabelText('Nome do terminal'), 'Balcão')
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put.some((req) => req.url === '/cash/registers/reg-1')).toBe(true))
    await ui.click(screen.getByRole('button', { name: 'Desativar' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/cash/registers/reg-1/deactivate')).toBe(true))
  })

  it('permite alterar e desativar forma de pagamento', async () => {
    api.onPut('/payment-methods/pm-1').reply(200, {
      id: 'pm-1', name: 'Espécie', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 1,
    })
    api.onPost('/payment-methods/pm-1/deactivate').reply(200, {
      id: 'pm-1', name: 'Espécie', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: false, sortOrder: 0, version: 2,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/caixa')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('tab', { name: 'Pagamentos' }))
    expect(await screen.findByRole('button', { name: 'Editar' })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Editar' }))
    const dialog = await screen.findByRole('dialog', { name: 'Editar forma de pagamento' })
    await ui.clear(within(dialog).getByLabelText('Nome'))
    await ui.type(within(dialog).getByLabelText('Nome'), 'Espécie')
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put.some((req) => req.url === '/payment-methods/pm-1')).toBe(true))
    await ui.click(screen.getByRole('button', { name: 'Desativar' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/payment-methods/pm-1/deactivate')).toBe(true))
  })
})
