import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('relatórios', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/reports').reply(200, {
      kind: 'SALES',
      from: '2026-10-01T00:00:00Z',
      to: '2026-11-01T00:00:00Z',
      headers: ['Número', 'Total'],
      rows: [['V-1', '10.00']],
    })
    api.onGet('/reports/export').reply(200, new Blob(['a']))
  })

  afterEach(() => api.restore())

  it('lista vendas e exporta csv', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/relatorios')
    expect(await screen.findByRole('heading', { name: 'Relatórios' })).toBeInTheDocument()
    expect(await screen.findByText('V-1')).toBeInTheDocument()

    const create = document.createElement.bind(document)
    const click = vi.fn()
    vi.spyOn(document, 'createElement').mockImplementation(((tag: string) => {
      if (tag === 'a') {
        return { click, set href(_v: string) {}, set download(_v: string) {} } as unknown as HTMLAnchorElement
      }
      return create(tag)
    }) as typeof document.createElement)
    vi.stubGlobal('URL', { ...URL, createObjectURL: () => 'blob:test', revokeObjectURL: () => undefined })

    const ui = userEvent.setup()
    await ui.click(screen.getByRole('button', { name: 'CSV' }))
    await waitFor(() => expect(api.history.get.some((item) => item.url === '/reports/export')).toBe(true))
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })
})
