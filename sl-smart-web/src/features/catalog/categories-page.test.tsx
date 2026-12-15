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
  })
})
