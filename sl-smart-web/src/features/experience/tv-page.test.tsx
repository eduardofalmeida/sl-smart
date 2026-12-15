import { screen } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('painel TV', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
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
        overdue: false,
        alerted: false,
        createdAt: '2026-10-30T12:00:00Z',
        items: [{ id: 'ki-1', tabItemId: 'ti-1', displayName: 'Picanha', quantity: '1', status: 'NEW', alerted: false, overdue: false }],
      },
    ])
  })

  afterEach(() => api.restore())

  it('mostra tickets em tela cheia', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/tv')
    expect(await screen.findByRole('heading', { name: 'Painel da cozinha' })).toBeInTheDocument()
    expect(await screen.findByText(/Picanha/)).toBeInTheDocument()
  })
})
