import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const tab = {
  id: 'tab-1',
  type: 'TABLE',
  status: 'OPEN',
  number: 'C-1',
  tableName: 'Mesa 1',
  covers: 2,
  subtotal: '49.90',
  discountAmount: '0',
  surchargeAmount: '0',
  total: '49.90',
  items: [{
    id: 'i-1', variantId: 'v-dish', productId: 'p-1', displayName: 'Picanha', quantity: '1',
    unitPrice: '49.90', addonTotal: '0', lineTotal: '49.90', status: 'PENDING', sendToKitchen: true,
    alerted: false, billed: false, addons: [],
  }],
  createdAt: '2026-10-30T12:00:00Z',
  version: 0,
}

const freeFloor = [
  { id: 't-1', storeId: 's', name: 'Mesa 1', seats: 4, status: 'OCCUPIED', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-2', storeId: 's', name: 'Mesa 2', seats: 2, status: 'FREE', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-3', storeId: 's', name: 'Mesa 3', seats: 6, status: 'RESERVED', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-4', storeId: 's', name: 'Mesa 4', seats: 4, status: 'OCCUPIED', posX: 0, posY: 0, active: true, version: 0 },
]

describe('comanda', () => {
  let api: MockAdapter
  let floor: typeof freeFloor

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    floor = []
    api.onGet('/dining-tables').reply(() => [200, floor])
    api.onGet('/tabs/tab-1').reply(200, tab)
    api.onGet('/catalog/store-items').reply(200, {
      content: [{ variantId: 'v-drink', productId: 'p-2', productName: 'Pilsen', displayName: 'Pilsen', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' }],
      page: 0, size: 40, totalElements: 1, totalPages: 1,
    })
    api.onGet('/payment-methods').reply(200, [
      { id: 'pm-cash', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0 },
    ])
  })

  afterEach(() => api.restore())

  it('lança bebida, envia prato e fecha a conta', async () => {
    api.onPost('/tabs/tab-1/items').reply(200, tab)
    api.onPost('/tabs/tab-1/send').reply(200, { ...tab, items: [{ ...tab.items[0], status: 'SENT' }] })
    api.onPost('/tabs/tab-1/close').reply(200, { ...tab, status: 'CLOSED' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /Pilsen/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    await ui.click(screen.getByRole('button', { name: 'Enviar à cozinha' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/send')).toBe(true))
    await ui.click(screen.getByRole('button', { name: 'Fechar conta' }))
    await ui.click(await screen.findByRole('button', { name: 'Dinheiro' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/close')).toBe(true))
  })

  it('prepara cupom simples e dispara impressão da conta', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    const ticket = document.querySelector('.print-ticket')
    expect(ticket).not.toBeNull()
    expect(ticket).toHaveTextContent('PRÉ-CONTA')
    expect(ticket).toHaveTextContent('Picanha')
    expect(ticket).toHaveTextContent('TOTAL')
    await ui.click(screen.getByRole('button', { name: 'Imprimir conta' }))
    expect(print).toHaveBeenCalled()
    print.mockRestore()
  })

  it('transfere a comanda para uma mesa livre ou reservada', async () => {
    floor = freeFloor
    api.onPost('/tabs/tab-1/transfer').reply(200, { ...tab, tableId: 't-2', tableName: 'Mesa 2' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Mais ações' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Transferir' }))
    const dialog = await screen.findByRole('dialog', { name: 'Transferir' })
    expect(dialog).toHaveTextContent('A comanda C-1 sai de Mesa 1')
    expect(screen.getByRole('button', { name: /Mesa 2/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Mesa 3/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Mesa 4/ })).not.toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: /Mesa 2/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/transfer')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/transfer')?.data as string)
    expect(body).toEqual({ tableId: 't-2' })
  })

  it('avisa quando não há mesa para receber a comanda', async () => {
    floor = [freeFloor[0]!]
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Mais ações' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Transferir' }))
    expect(await screen.findByText('Não há mesa livre ou reservada para receber esta comanda.')).toBeInTheDocument()
  })
})
