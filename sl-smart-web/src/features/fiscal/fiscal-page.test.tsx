import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

function page<T>(content: T[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

describe('tela fiscal', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/fiscal/provider').reply(200, {
      provider: 'mock',
      mock: true,
      homologated: false,
      certificateConfigured: false,
      message: 'Provedor mock ativo — documentos sem validade fiscal.',
    })
    api.onGet('/fiscal/documents').reply(200, page([]))
  })

  afterEach(() => api.restore())

  it('emite documento mock e avisa que não é válido', async () => {
    api.onPost('/fiscal/documents').reply(201, {
      id: 'fis-1',
      saleId: 'sale-1',
      kind: 'NFCE',
      status: 'ISSUED',
      number: 1,
      series: 1,
      mock: true,
      valid: false,
      createdAt: '2026-10-30T18:00:00Z',
      updatedAt: '2026-10-30T18:00:00Z',
      version: 1,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/fiscal')
    const ui = userEvent.setup()

    expect(await screen.findByRole('heading', { name: 'Fiscal' })).toBeInTheDocument()
    expect(await screen.findByText(/provedor mock/i)).toBeInTheDocument()
    await ui.type(screen.getByLabelText('ID da venda'), '11111111-1111-4111-8111-111111111111')
    await ui.click(screen.getByRole('button', { name: 'Emitir' }))

    await waitFor(() => expect(api.history.post.some((item) => item.url === '/fiscal/documents')).toBe(true))
    expect(JSON.parse(api.history.post.find((item) => item.url === '/fiscal/documents')?.data as string)).toMatchObject({
      kind: 'NFCE',
    })
  })
})
