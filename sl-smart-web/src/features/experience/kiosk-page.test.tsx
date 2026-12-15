import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

function page<T>(content: T[]) {
  return { content, page: 0, size: 40, totalElements: content.length, totalPages: 1 }
}

describe('quiosque', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/pos/context').reply(200, {
      session: {
        id: 'sess-1',
        storeId: '11111111-1111-4111-8111-111111111111',
        registerId: 'reg-1',
        registerName: 'PDV 1',
        openedBy: 'u',
        openedAt: '2026-10-30T12:00:00Z',
        status: 'OPEN',
        openingFund: '50.00',
        movements: [],
        version: 0,
      },
      operator: { hasOperationPin: false },
      paymentMethods: [
        { id: 'pm-cash', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0 },
      ],
      categories: [],
      favoriteVariantIds: [],
    })
    api.onGet('/catalog/store-items').reply(200, page([
      { variantId: 'v-1', productId: 'p-1', productName: 'Pilsen', displayName: 'Pilsen 600ml', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' },
    ]))
    api.onPost('/sales').reply(201, { id: 'sale-1', number: 'V-9', status: 'COMPLETED' })
  })

  afterEach(() => api.restore())

  it('vende com um toque em dinheiro', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/quiosque')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Quiosque' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /Pilsen 600ml/ }))
    await ui.click(screen.getByRole('button', { name: 'Pagar agora' }))
    await waitFor(() => expect(api.history.post.some((item) => item.url === '/sales')).toBe(true))
  })
})
