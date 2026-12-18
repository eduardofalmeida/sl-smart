import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { AddonGroup } from './api/catalog-api'

function group(overrides: Partial<AddonGroup> = {}): AddonGroup {
  return {
    id: 'ag-1',
    name: 'Gelo',
    minSelect: 0,
    maxSelect: 2,
    active: true,
    options: [{ id: 'opt-1', name: 'Gelo extra', price: '2.00', active: true }],
    productCount: 1,
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-01T10:00:00Z',
    version: 1,
    ...overrides,
  }
}

describe('tela de adicionais', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
  })

  afterEach(() => api.restore())

  it('cadastra grupo com opção e preço', async () => {
    api.onGet('/catalog/addon-groups').reply(200, [])
    api.onPost('/catalog/addon-groups').reply(201, group())
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/adicionais')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo grupo' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo grupo de adicionais' })
    const names = within(sheet).getAllByLabelText('Nome')
    const groupName = names[0]
    const optionName = names[1]
    if (!groupName || !optionName) throw new Error('campos de nome ausentes')
    await ui.type(groupName, 'Gelo')
    await ui.type(optionName, 'Gelo extra')
    await ui.clear(within(sheet).getByLabelText('Preço'))
    await ui.type(within(sheet).getByLabelText('Preço'), '2.00')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({
      name: 'Gelo',
      minSelect: 0,
      maxSelect: 1,
      options: [{ name: 'Gelo extra', price: '2.00', active: true }],
    })
  })

  it('liga o adicional a um insumo que baixa do estoque', async () => {
    api.onGet('/catalog/addon-groups').reply(200, [])
    api.onGet('/catalog/variants').reply(200, {
      content: [{ variantId: 'v-bacon', productId: 'p-bacon', productName: 'Bacon', displayName: 'Bacon', unit: 'KG', productType: 'STANDARD', sellable: false, active: true, salePrice: '0' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    })
    api.onPost('/catalog/addon-groups').reply(201, group())
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/adicionais')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo grupo' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo grupo de adicionais' })
    const names = within(sheet).getAllByLabelText('Nome')
    await ui.type(names[0] as HTMLElement, 'Extras')
    await ui.type(names[1] as HTMLElement, 'Bacon extra')
    await ui.clear(within(sheet).getByLabelText('Preço'))
    await ui.type(within(sheet).getByLabelText('Preço'), '4.00')
    await ui.type(within(sheet).getByLabelText('Insumo baixado do estoque'), 'Ba')
    await ui.click(await screen.findByRole('button', { name: /Bacon/ }))
    const quantity = await within(sheet).findByLabelText('Quantidade (kg)')
    await ui.clear(quantity)
    await ui.type(quantity, '0,030')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({
      options: [{ name: 'Bacon extra', price: '4.00', ingredientVariantId: 'v-bacon', ingredientQuantity: '0.030' }],
    })
  })
})
