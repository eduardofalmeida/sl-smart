import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('assistente', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/assistant/queries').reply(200, [
      { key: 'SALES_TODAY', title: 'Vendas de hoje', description: 'Faturamento' },
    ])
    api.onPost('/assistant/ask').reply(200, {
      key: 'SALES_TODAY',
      title: 'Vendas de hoje',
      data: { revenue: '80.00', count: 2 },
    })
  })

  afterEach(() => api.restore())

  it('executa consulta pré-definida', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/assistente')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Assistente' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: 'Vendas de hoje' }))
    await waitFor(() => expect(api.history.post.some((item) => item.url === '/assistant/ask')).toBe(true))
    expect(await screen.findByText(/80.00/)).toBeInTheDocument()
  })
})
