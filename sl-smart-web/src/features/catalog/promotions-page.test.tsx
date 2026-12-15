import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { PriceRule } from './api/catalog-api'

const RULE: PriceRule = {
  id: 'pr-1',
  name: 'Happy hour chopp',
  discountType: 'PERCENT',
  discountValue: '10',
  active: true,
  targets: [{ kind: 'CATEGORY', id: 'cat-1', name: 'Chopes' }],
  allStores: true,
  stores: [],
  daysOfWeek: ['FRIDAY'],
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 1,
}

describe('tela de promoções', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/catalog/categories').reply(200, [
      {
        id: 'cat-1',
        name: 'Chopes',
        sortOrder: 0,
        active: true,
        productCount: 1,
        createdAt: '2026-10-01T10:00:00Z',
        updatedAt: '2026-10-01T10:00:00Z',
        version: 1,
      },
    ])
    api.onGet('/catalog/variants').reply(200, { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })
  })

  afterEach(() => api.restore())

  it('cadastra promoção percentual para uma categoria', async () => {
    api.onGet('/catalog/price-rules').reply(200, {
      content: [RULE],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    })
    api.onPost('/catalog/price-rules').reply(201, RULE)
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/promocoes')
    const ui = userEvent.setup()

    expect(await screen.findByRole('row', { name: /Happy hour chopp/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Nova promoção' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova promoção' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Happy hour chopp')
    await ui.type(within(sheet).getByLabelText('Valor'), '10')
    await ui.selectOptions(within(sheet).getByLabelText('Adicionar categoria'), 'cat-1')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({
      name: 'Happy hour chopp',
      discountType: 'PERCENT',
      discountValue: '10',
      targets: [{ kind: 'CATEGORY', id: 'cat-1' }],
      storeIds: [],
    })
  })
})
