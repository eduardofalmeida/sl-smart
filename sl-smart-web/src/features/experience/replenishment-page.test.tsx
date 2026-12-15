import { screen } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('reposição', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/insights/replenishment').reply(200, [
      { variantId: 'v-1', productName: 'Pilsen', variantName: '600ml', quantity: '1.000', minStock: '4.000', suggested: '7.000' },
    ])
  })

  afterEach(() => api.restore())

  it('lista itens abaixo do mínimo', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/reposicao')
    expect(await screen.findByRole('heading', { name: 'Sugestão de reposição' })).toBeInTheDocument()
    expect(await screen.findByText(/Pilsen/)).toBeInTheDocument()
    expect(screen.getByText('7')).toBeInTheDocument()
  })
})
