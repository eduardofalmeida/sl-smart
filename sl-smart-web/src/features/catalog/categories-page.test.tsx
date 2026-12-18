import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { Category } from './api/catalog-api'

function category(overrides: Partial<Category> = {}): Category {
  return {
    id: 'cat-1',
    name: 'Destilados',
    sortOrder: 0,
    active: true,
    productCount: 3,
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-01T10:00:00Z',
    version: 1,
    ...overrides,
  }
}

describe('tela de categorias', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
  })

  afterEach(() => api.restore())

  it('lista categorias e cadastra uma raiz', async () => {
    api.onGet('/catalog/categories').reply(200, [category(), category({ id: 'cat-2', name: 'Gin', parentId: 'cat-1' })])
    api.onPost('/catalog/categories').reply(201, category({ id: 'cat-3', name: 'Vinhos' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/categorias')
    const ui = userEvent.setup()

    expect(await screen.findByRole('row', { name: /Destilados/ })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Gin/ })).toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: 'Nova categoria' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova categoria' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Vinhos')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({ name: 'Vinhos', sortOrder: 0 })
    expect(JSON.parse(api.history.post?.[0]?.data as string).kitchenStationCode).toBeUndefined()
  })

  it('define a estação do KDS da categoria', async () => {
    api.onGet('/kitchen/stations').reply(200, [
      { id: 'st-1', name: 'Cozinha', code: 'KITCHEN', alertAfterMinutes: 15, sortOrder: 0, active: true, version: 0 },
      { id: 'st-2', name: 'Bar', code: 'BAR', alertAfterMinutes: 8, sortOrder: 3, active: true, version: 0 },
    ])
    api.onGet('/catalog/categories').reply(200, [category({ kitchenStationCode: 'OLD' })])
    api.onPut('/catalog/categories/cat-1').reply(200, category({ kitchenStationCode: 'BAR' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/categorias')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Ações para Destilados' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Editar' }))
    const sheet = await screen.findByRole('dialog', { name: 'Editar categoria' })
    const field = within(sheet).getByRole('combobox', { name: 'Estação do KDS' })
    expect(field).toHaveTextContent('OLD (não existe nesta loja)')
    await ui.click(field)
    await ui.click(await screen.findByRole('option', { name: 'Bar' }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put[0]?.data as string)).toMatchObject({ kitchenStationCode: 'BAR', version: 1 })
  })

  it('marca a categoria como isenta de taxa de serviço', async () => {
    api.onGet('/catalog/categories').reply(200, [category()])
    api.onPost('/catalog/categories').reply(201, category({ id: 'cat-9', name: 'Couvert', serviceFeeExempt: true }))
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/categorias')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Nova categoria' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova categoria' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Couvert')
    await ui.click(within(sheet).getByLabelText('Isento de taxa de serviço'))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post[0]?.data as string)).toMatchObject({ name: 'Couvert', serviceFeeExempt: true })
  })
})
