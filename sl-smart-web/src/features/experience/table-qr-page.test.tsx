import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'

describe('cardápio QR da mesa', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    api.onGet('/public/tables/qr1234567890abcd').reply(200, {
      tableId: 't-1',
      tableName: 'Mesa 1',
      qrToken: 'qr1234567890abcd',
      storeSlug: 'adega',
      storeName: 'Adega',
      menu: [
        { variantId: 'v-1', productId: 'p-1', productName: 'Pilsen', displayName: 'Pilsen 600ml', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' },
      ],
    })
    api.onPost('/public/tables/qr1234567890abcd/orders').reply(201, {
      id: 'tab-1',
      number: 'C-9',
      status: 'OPEN',
      items: [],
    })
  })

  afterEach(() => api.restore())

  it('adiciona item e envia sem login', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/mesa/qr1234567890abcd')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Mesa 1' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /Pilsen 600ml/ }))
    // O nome identifica a comanda do cliente na mesa (D-125): sem ele, o pedido não sai.
    const send = screen.getByRole('button', { name: 'Enviar à mesa' })
    expect(send).toBeDisabled()
    await ui.type(screen.getByLabelText('Seu nome'), ' Ana ')
    await ui.click(send)
    await waitFor(() => expect(api.history.post.some((item) => item.url === '/public/tables/qr1234567890abcd/orders')).toBe(true))
    expect(JSON.parse(api.history.post[0]?.data as string)).toMatchObject({ guestName: 'Ana' })
    expect(await screen.findByText('Comanda C-9')).toBeInTheDocument()
  })
})
