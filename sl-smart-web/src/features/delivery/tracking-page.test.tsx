import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'

const store = {
  slug: 'loja-centro',
  name: 'Adega Centro',
  type: 'ADEGA',
  phone: '1133334444',
  whatsapp: '11988887777',
  timezone: 'America/Sao_Paulo',
  open: true,
  deliveryEnabled: true,
  pickupEnabled: true,
  minOrderAmount: '0.00',
  prepMinutes: 30,
  serviceFee: '0.00',
  requireAdult: false,
  hours: [],
  paymentMethods: [],
}

describe('acompanhamento público', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    api.onGet('/public/stores/loja-centro').reply(200, store)
  })

  afterEach(() => api.restore())

  it('abre a busca de pedido sem código e consulta por telefone', async () => {
    api.onGet('/public/stores/loja-centro/orders').reply(200, [
      {
        number: 'D-1',
        status: 'PREPARING',
        fulfillment: 'DELIVERY',
        total: '40.00',
        createdAt: '2026-10-30T12:00:00Z',
      },
    ])
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/loja-centro/pedido')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Acompanhar pedido' })).toBeInTheDocument()
    await ui.type(screen.getByLabelText('Telefone do pedido'), '11988887777')
    await ui.click(screen.getByRole('button', { name: 'Buscar pelo telefone' }))
    await waitFor(() => expect(api.history.get.some((req) => req.url?.startsWith('/public/stores/loja-centro/orders'))).toBe(true))
    expect(await screen.findByText('D-1')).toBeInTheDocument()
  })

  it('mostra o pedido e o atalho de WhatsApp com o número', async () => {
    api.onGet('/public/stores/loja-centro/orders/ABC123').reply(200, {
      id: 'o1',
      number: 'D-1',
      trackingCode: 'ABC123',
      status: 'READY',
      fulfillment: 'DELIVERY',
      customerName: 'Ana',
      customerPhone: '11988887777',
      addressLine: 'Rua A, 1',
      subtotal: '40.00',
      discountAmount: '0',
      deliveryFee: '5.00',
      serviceFee: '0',
      total: '45.00',
      paymentKind: 'PIX',
      adultConfirmed: true,
      stockState: 'RESERVED',
      createdAt: '2026-10-30T12:00:00Z',
      items: [{ id: 'i1', variantId: 'v1', displayName: 'Pilsen', quantity: '1', unitPrice: '40.00', addonTotal: '0', lineTotal: '40.00', sendToKitchen: false, addons: [] }],
      history: [{ toStatus: 'NEW', createdAt: '2026-10-30T12:00:00Z' }, { toStatus: 'READY', createdAt: '2026-10-30T12:20:00Z' }],
      version: 1,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/loja-centro/pedido/ABC123?phone=11988887777')
    expect(await screen.findByRole('heading', { name: 'Pedido D-1' })).toBeInTheDocument()
    expect(screen.getByText(/Pilsen/)).toBeInTheDocument()
    const wa = screen.getByRole('link', { name: 'Falar sobre este pedido no WhatsApp' })
    expect(wa).toHaveAttribute('href', expect.stringContaining('wa.me/5511988887777'))
    expect(wa.getAttribute('href')).toContain(encodeURIComponent('D-1'))
    expect(screen.getByRole('contentinfo')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'WhatsApp da loja' })).toHaveAttribute(
      'href',
      expect.stringContaining('wa.me/5511988887777'),
    )
  })
})
