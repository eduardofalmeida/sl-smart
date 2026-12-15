import { screen } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const COLUMNS = ['Novos', 'Aceitos', 'Preparo', 'Prontos', 'Rota', 'Entregues', 'Recusados', 'Cancelados']

describe('quadro de delivery', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/delivery/orders').reply(200, [
      {
        id: 'd-1',
        number: 'D-41',
        trackingCode: 'ABC',
        status: 'DELIVERED',
        fulfillment: 'DELIVERY',
        customerName: 'Marina',
        customerPhone: '11999990000',
        addressLine: 'Rua A, 10',
        subtotal: '20.00',
        discountAmount: '0.00',
        deliveryFee: '0.00',
        serviceFee: '0.00',
        total: '20.00',
        paymentKind: 'PIX',
        adultConfirmed: true,
        stockState: 'CONSUMED',
        createdAt: '2026-11-03T18:00:00Z',
        items: [],
        history: [],
        version: 1,
      },
    ])
    api.onGet('/delivery/couriers').reply(200, [])
    api.onGet('/delivery/settings').reply(200, {
      acceptingOrders: true,
      open: true,
      deliveryEnabled: true,
      pickupEnabled: true,
      minOrderAmount: '0.00',
      prepMinutes: 30,
      serviceFee: '0.00',
      stockDeductOn: 'DELIVER',
      requireAdult: true,
      version: 1,
    })
  })

  afterEach(() => api.restore())

  it('mostra todas as situações na mesma tela', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery')

    for (const title of COLUMNS) {
      expect(await screen.findByRole('heading', { name: new RegExp(`^${title}`) })).toBeInTheDocument()
    }
    expect(screen.queryByRole('tablist', { name: 'Situações do kanban' })).not.toBeInTheDocument()
    expect(screen.getByText('D-41')).toBeInTheDocument()
    expect(screen.getByText('Marina · 11999990000')).toBeInTheDocument()
  })
})
