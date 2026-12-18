import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { Balance, Movement } from './api/inventory-api'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

const balance: Balance = {
  variantId: 'v-1',
  productId: 'p-1',
  productName: 'Pilsen 600ml',
  displayName: 'Pilsen 600ml',
  unit: 'UN',
  quantity: '4.000',
  reservedQuantity: '0',
  available: '4.000',
  avgCost: '5.00',
  minStock: '10',
  lowStock: true,
  lots: [],
}

const movement: Movement = {
  id: 'm-1',
  storeId: 's-1',
  variantId: 'v-1',
  displayName: 'Pilsen 600ml',
  direction: 'IN',
  reason: 'PURCHASE',
  quantity: '4.000',
  unitCost: '5.00',
  balanceAfter: '4.000',
  avgCostAfter: '5.00',
  createdAt: '2026-10-30T12:00:00Z',
}

describe('tela de estoque', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/stock/balances').reply(200, page([balance]))
    api.onGet('/stock/alerts').reply(200, { lowStock: [balance], expiringLots: [] })
    api.onGet('/stock/movements').reply(200, page([movement]))
    api.onGet('/stock/transfers').reply(200, page([]))
    api.onGet('/stock/counts').reply(200, page([]))
  })

  afterEach(() => api.restore())

  it('lista saldos e lança uma entrada', async () => {
    api.onGet('/catalog/variants').reply(200, page([{ variantId: 'v-1', displayName: 'Pilsen 600ml', salePrice: '8.90' }]))
    api.onPost('/stock/movements').reply(201, movement)
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque')
    const ui = userEvent.setup()

    expect(await screen.findByRole('heading', { name: 'Estoque' })).toBeInTheDocument()
    expect(await screen.findByRole('row', { name: /Pilsen 600ml/ })).toBeInTheDocument()
    expect(screen.getAllByText('Abaixo do mínimo').length).toBeGreaterThan(0)
    expect(screen.getByRole('columnheader', { name: 'Disponível' })).toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: 'Nova movimentação' }))
    const sheet = await screen.findByRole('dialog', { name: 'Lançar movimentação' })
    await ui.type(within(sheet).getByLabelText('Produto'), 'Pi')
    await ui.click(await screen.findByRole('button', { name: /Pilsen 600ml/ }))
    await ui.type(within(sheet).getByLabelText('Quantidade'), '4')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({
      variantId: 'v-1',
      reason: 'PURCHASE',
      quantity: '4',
    })
  })

  it('altera a regra de venda com insumo insuficiente', async () => {
    api.onGet('/stock/settings').reply(200, { shortagePolicy: 'WARN' })
    api.onPut('/stock/settings').reply(200, { shortagePolicy: 'BLOCK' })
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Regras de estoque' }))
    const dialog = await screen.findByRole('dialog', { name: 'Regras de estoque' })
    expect(await within(dialog).findByRole('radio', { name: /Avisar e vender/ })).toBeChecked()
    await ui.click(within(dialog).getByRole('radio', { name: /Bloquear a venda/ }))
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put?.[0]?.data as string)).toEqual({ shortagePolicy: 'BLOCK' })
  })
})
