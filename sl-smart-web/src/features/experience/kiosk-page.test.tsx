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
      categories: [{ id: 'cat-drinks', name: 'Bebidas', parentId: null }],
      favoriteVariantIds: [],
    })
    api.onGet('/catalog/store-items').reply(200, page([
      { variantId: 'v-1', productId: 'p-1', productName: 'Pilsen', displayName: 'Pilsen 600ml', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' },
    ]))
    api.onGet('/pos/items/v-1').reply(200, { item: { variantId: 'v-1' }, addonGroups: [] })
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
    const body = JSON.parse(api.history.post.find((item) => item.url === '/sales')?.data as string)
    expect(body.items).toEqual([{ variantId: 'v-1', quantity: '1', addonIds: [] }])
  })

  it('pede complementos, cobra o adicional e filtra por categoria', async () => {
    api.onGet('/catalog/store-items').reply(200, page([
      { variantId: 'v-2', productId: 'p-2', productName: 'Caipirinha', displayName: 'Caipirinha', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: true, price: '20.00' },
    ]))
    api.onGet('/pos/items/v-2').reply(200, {
      item: { variantId: 'v-2' },
      addonGroups: [{
        id: 'g-1', name: 'Fruta', minSelect: 0, maxSelect: 2,
        options: [{ id: 'a-kiwi', name: 'Kiwi', price: '4.00', active: true }],
      }],
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/quiosque')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('tab', { name: 'Bebidas' }))
    await waitFor(() => expect(api.history.get.some((req) => req.url === '/catalog/store-items' && req.params?.categoryId === 'cat-drinks')).toBe(true))
    await ui.click(await screen.findByRole('button', { name: /Caipirinha/ }))
    await screen.findByRole('dialog', { name: 'Caipirinha' })
    await ui.click(screen.getByRole('checkbox', { name: /Kiwi/ }))
    await ui.click(screen.getByRole('button', { name: 'Adicionar ao carrinho' }))
    expect(await screen.findAllByText(/24,00/)).not.toHaveLength(0)
    await ui.click(screen.getByRole('button', { name: 'Pagar agora' }))
    await waitFor(() => expect(api.history.post.some((item) => item.url === '/sales')).toBe(true))
    const body = JSON.parse(api.history.post.find((item) => item.url === '/sales')?.data as string)
    expect(body.items).toEqual([{ variantId: 'v-2', quantity: '1', addonIds: ['a-kiwi'] }])
    expect(body.payments[0].amount).toBe('24.00')
  })
})
