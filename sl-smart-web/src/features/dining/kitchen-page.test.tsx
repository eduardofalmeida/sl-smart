import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('cozinha', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/kitchen/stations').reply(200, [
      { id: 'st-1', name: 'Cozinha', code: 'KITCHEN', alertAfterMinutes: 15, sortOrder: 0, active: true, version: 0 },
    ])
    api.onGet('/kitchen/tickets').reply(200, [
      {
        id: 'k-1',
        stationId: 'st-1',
        stationName: 'Cozinha',
        tabId: 'tab-1',
        tabNumber: 'C-1',
        tableName: 'Mesa 1',
        number: 'K-1',
        status: 'NEW',
        overdue: true,
        alerted: false,
        createdAt: '2026-10-30T12:00:00Z',
        items: [{ id: 'ki-1', tabItemId: 'ti-1', displayName: 'Picanha', quantity: '1', status: 'NEW', alerted: false, overdue: true }],
      },
    ])
  })

  afterEach(() => api.restore())

  it('lista ticket novo e avança para em preparo', async () => {
    api.onPost('/kitchen/tickets/k-1/advance').reply(200, { id: 'k-1', status: 'PREPARING', items: [] })
    renderRoutes(buildRoutes({ includeDev: false }), '/cozinha')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Cozinha' })).toBeInTheDocument()
    expect(await screen.findByText(/Picanha/)).toBeInTheDocument()
    expect(screen.getByText('Atrasado')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Iniciar' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/kitchen/tickets/k-1/advance')).toBe(true))
  })
})
