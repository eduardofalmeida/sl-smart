import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { Supplier } from './api/inventory-api'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

const supplier: Supplier = {
  id: 'sup-1',
  name: 'Ambev',
  active: true,
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 1,
}

describe('tela de fornecedores', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/suppliers').reply(200, page([supplier]))
  })

  afterEach(() => api.restore())

  it('lista e cadastra fornecedor', async () => {
    api.onPost('/suppliers').reply(201, { ...supplier, id: 'sup-2', name: 'Heineken' })
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/fornecedores')
    const ui = userEvent.setup()

    expect(await screen.findByRole('row', { name: /Ambev/ })).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    expect(within(nav).getByRole('link', { name: 'Fornecedores' })).toHaveAttribute('aria-current', 'page')
    expect(within(nav).getByRole('link', { name: 'Saldos' })).not.toHaveAttribute('aria-current')
    const crumb = screen.getByRole('navigation', { name: 'Trilha de navegação' })
    expect(within(crumb).getByText('Estoque')).toBeInTheDocument()
    expect(within(crumb).getByText('Fornecedores')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Novo fornecedor' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo fornecedor' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Heineken')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({ name: 'Heineken' })
  })
})
