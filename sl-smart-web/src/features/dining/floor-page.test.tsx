import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('comandas — mapa', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/dining-tables').reply(200, [
      { id: 't-1', storeId: 's', name: 'Mesa 1', seats: 4, status: 'FREE', posX: 40, posY: 40, active: true, version: 0 },
    ])
  })

  afterEach(() => api.restore())

  it('abre mesa livre e navega para a comanda', async () => {
    api.onPost('/tabs').reply(201, {
      id: 'tab-1',
      type: 'TABLE',
      status: 'OPEN',
      number: 'C-1',
      tableId: 't-1',
      tableName: 'Mesa 1',
      covers: 2,
      subtotal: '0',
      discountAmount: '0',
      surchargeAmount: '0',
      total: '0',
      items: [],
      createdAt: '2026-10-30T12:00:00Z',
      version: 0,
    })
    api.onGet('/tabs/tab-1').reply(200, {
      id: 'tab-1', type: 'TABLE', status: 'OPEN', number: 'C-1', tableName: 'Mesa 1', covers: 2,
      subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [], createdAt: '2026-10-30T12:00:00Z', version: 0,
    })
    api.onGet('/catalog/store-items').reply(200, { content: [], page: 0, size: 40, totalElements: 0, totalPages: 0 })
    api.onGet('/payment-methods').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Comandas' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /Mesa 1/ }))
    const dialog = await screen.findByRole('dialog', { name: /Abrir mesa/ })
    await ui.click(dialog.querySelector('button[type="submit"]') as HTMLButtonElement)
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs')).toBe(true))
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
  })
})
