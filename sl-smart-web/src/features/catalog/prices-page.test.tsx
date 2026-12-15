import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { StorePriceRow } from './api/catalog-api'

const ROW: StorePriceRow = {
  productId: 'p-1',
  productName: 'Chopp pilsen',
  categoryName: 'Chopes',
  type: 'STANDARD',
  unit: 'UN',
  active: true,
  available: true,
  variants: [{ variantId: 'v-1', name: '', code: 'CHOPP', active: true, basePrice: '18.00' }],
}

describe('tela de preços da loja', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
  })

  afterEach(() => api.restore())

  it('grava preço próprio e disponibilidade da loja ativa', async () => {
    api.onGet('/catalog/categories').reply(200, [])
    api.onGet('/catalog/store-prices').reply(200, {
      content: [ROW],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    })
    api.onPut('/catalog/store-prices').reply(204)
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/precos')
    const ui = userEvent.setup()

    const input = await screen.findByLabelText('Preço da loja')
    await ui.type(input, '16.50')
    await ui.click(screen.getByLabelText('Disponível nesta loja'))
    await ui.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put?.[0]?.data as string)).toEqual({
      prices: [{ variantId: 'v-1', salePrice: '16.50' }],
      availability: [{ productId: 'p-1', available: false }],
    })
  })
})
