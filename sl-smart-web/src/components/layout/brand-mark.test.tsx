import { screen } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { ownerUser, signIn, STORE_A } from '@/test/session'

describe('marca no topo do menu', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
  })

  afterEach(() => api.restore())

  it('mostra o logo da loja ativa no menu', async () => {
    signIn(
      api,
      ownerUser({
        stores: [{ ...STORE_A, logoUrl: '/api/v1/public/media/logo-sm.jpg' }],
      }),
    )
    api.onGet('/stores').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')

    const logos = await screen.findAllByRole('img', { name: 'Logo de Loja Centro' })
    expect(logos.length).toBeGreaterThan(0)
    expect(logos[0]).toHaveAttribute('src', '/api/v1/public/media/logo-sm.jpg')
  })
})
