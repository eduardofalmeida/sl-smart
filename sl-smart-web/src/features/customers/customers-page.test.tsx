import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { Customer } from './api/customers-api'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

const customer: Customer = {
  id: 'cus-1',
  name: 'Maria Souza',
  active: true,
  creditLimit: '100.00',
  creditBalance: '0.00',
  creditAvailable: '100.00',
  loyaltyPoints: 10,
  marketingConsent: true,
  averageTicket: '20.00',
  purchaseCount: 1,
  addresses: [],
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 1,
}

describe('tela de clientes', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/customers').reply(200, page([customer]))
  })

  afterEach(() => api.restore())

  it('lista e cadastra cliente', async () => {
    api.onPost('/customers').reply(201, { ...customer, id: 'cus-2', name: 'João Lima' })
    renderRoutes(buildRoutes({ includeDev: false }), '/clientes')
    const ui = userEvent.setup()

    expect(await screen.findByRole('row', { name: /Maria Souza/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Novo cliente' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo cliente' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'João Lima')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toMatchObject({ name: 'João Lima' })
  })

  it('anonimiza cliente', async () => {
    api.onPost('/customers/cus-1/anonymize').reply(200, { ...customer, name: 'Cliente anonimizado', active: false })
    renderRoutes(buildRoutes({ includeDev: false }), '/clientes')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Ações para Maria Souza' }))
    await ui.click(screen.getByRole('menuitem', { name: 'Anonimizar' }))
    await ui.click(await screen.findByRole('button', { name: 'Confirmar' }))

    await waitFor(() => expect(api.history.post.some((item) => item.url === '/customers/cus-1/anonymize')).toBe(true))
  })
})
