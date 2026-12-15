import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { PurchaseOrder } from './api/inventory-api'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

const order: PurchaseOrder = {
  id: 'po-1',
  number: 'PC-20261030-A1B2',
  storeId: 's-1',
  supplierId: 'sup-1',
  supplierName: 'Ambev',
  status: 'DRAFT',
  items: [],
  createdAt: '2026-10-30T12:00:00Z',
  updatedAt: '2026-10-30T12:00:00Z',
  version: 1,
}

describe('tela de pedidos de compra', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/purchase-orders').reply(200, page([order]))
  })

  afterEach(() => api.restore())

  it('lista o pedido e marca como enviado', async () => {
    api.onPost('/purchase-orders/po-1/send').reply(200, { ...order, status: 'SENT' })
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/compras')
    const ui = userEvent.setup()

    expect(await screen.findByRole('heading', { name: 'Pedidos de compra' })).toBeInTheDocument()
    expect(await screen.findByRole('row', { name: /PC-20261030-A1B2/ })).toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: 'Marcar enviado' }))
    await ui.click(await screen.findByRole('button', { name: 'Confirmar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(api.history.post?.[0]?.url).toBe('/purchase-orders/po-1/send')
  })
})
