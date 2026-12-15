import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { ownerUser, signIn, STORE_A } from '@/test/session'

describe('checklist de primeiros passos', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    localStorage.clear()
    signIn(api, ownerUser({ stores: [STORE_A], permissions: ownerUser().permissions.filter((p) => p !== 'REPORTS_VIEW') }))
    api.onGet('/public/system/status').reply(200, {
      application: 'sl-smart-api',
      version: '0.1.0',
      serverTime: '2026-11-03T12:00:00Z',
    })
    api.onGet('/stores').reply(200, [{
      id: STORE_A.id,
      name: STORE_A.name,
      slug: STORE_A.slug,
      type: STORE_A.type,
      timezone: 'America/Sao_Paulo',
      active: true,
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
      version: 0,
    }])
    api.onGet('/company').reply(200, {
      id: 'c1',
      legalName: 'Adega',
      tradeName: 'Adega',
      document: '123',
      timezone: 'America/Sao_Paulo',
      locale: 'pt-BR',
      currency: 'BRL',
      status: 'ACTIVE',
      createdAt: '',
      updatedAt: '',
      version: 0,
    })
    api.onGet('/catalog/products').reply(200, {
      content: [],
      page: 0,
      size: 1,
      totalElements: 0,
      totalPages: 0,
    })
    api.onGet('/delivery/hours').reply(200, [])
    api.onGet('/cash/registers').reply(200, [])
  })

  afterEach(() => api.restore())

  it('mostra o guia incompleto na home e permite dispensar', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/')
    expect(await screen.findByRole('heading', { name: 'Primeiros passos' })).toBeInTheDocument()
    expect(screen.getByText(/0 de 5 concluídos/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Continuar: Dados da loja/i })).toHaveAttribute('href', '/lojas')

    const ui = userEvent.setup()
    await ui.click(screen.getByRole('button', { name: 'Dispensar checklist' }))
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Primeiros passos' })).not.toBeInTheDocument())
  })
})
