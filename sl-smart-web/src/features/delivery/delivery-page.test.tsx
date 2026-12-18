import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const COLUMNS = ['Novos', 'Aceitos', 'Preparo', 'Prontos', 'Rota', 'Entregues', 'Recusados', 'Cancelados']

function order(overrides: Record<string, unknown>) {
  return {
    trackingCode: 'XYZ',
    fulfillment: 'DELIVERY',
    customerName: 'Rui',
    customerPhone: '11988880000',
    addressLine: 'Rua B, 20',
    subtotal: '30.00',
    discountAmount: '0.00',
    deliveryFee: '0.00',
    serviceFee: '0.00',
    total: '30.00',
    paymentKind: 'CASH',
    adultConfirmed: true,
    createdAt: '2026-11-03T18:10:00Z',
    items: [],
    history: [],
    version: 1,
    ...overrides,
  }
}

describe('quadro de delivery', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/delivery/orders').reply(200, [
      order({ id: 'd-2', number: 'D-42', status: 'DISPATCHED', courierId: 'c-1', stockState: 'RESERVED' }),
      order({ id: 'd-3', number: 'D-43', status: 'ACCEPTED', stockState: 'RESERVED' }),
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

  it('volta o pedido em rota para prontos com motivo obrigatório', async () => {
    api.onPost('/delivery/orders/d-2/step-back').reply(200, order({ id: 'd-2', number: 'D-42', status: 'READY' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Voltar D-42 para Prontos' }))
    expect(screen.queryByRole('button', { name: /Voltar D-43/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Voltar D-41/ })).not.toBeInTheDocument()
    const dialog = await screen.findByRole('dialog', { name: 'Voltar etapa do pedido D-42' })
    expect(dialog).toHaveTextContent('O entregador sai do pedido')
    const confirm = within(dialog).getByRole('button', { name: 'Voltar etapa' })
    expect(confirm).toBeDisabled()
    await ui.type(within(dialog).getByLabelText('Motivo'), '   ')
    expect(confirm).toBeDisabled()
    await ui.type(within(dialog).getByLabelText('Motivo'), 'Entregador trocou de rota')
    await ui.click(confirm)

    await waitFor(() => expect(api.history.post.some((req) => req.url === '/delivery/orders/d-2/step-back')).toBe(true))
    const request = api.history.post.find((req) => req.url === '/delivery/orders/d-2/step-back')
    expect(JSON.parse(request?.data as string)).toEqual({ reason: 'Entregador trocou de rota' })
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })
})
