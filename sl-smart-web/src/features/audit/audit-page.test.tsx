import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { AuditLog } from './api/audit-api'

const ENTRY: AuditLog = {
  id: 'a-1',
  actorType: 'USER',
  actorEmail: 'ana@adega.test',
  action: 'USER_UPDATED',
  entityType: 'USER',
  entityId: 'u-1',
  oldValue: { fullName: 'Caio' },
  newValue: { fullName: 'Caio Caixa' },
  requestId: 'req-1',
  ipAddress: '10.0.0.1',
  createdAt: '2026-10-30T15:00:00Z',
}

describe('tela de auditoria', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/audit-logs').reply(200, { content: [ENTRY], page: 0, size: 20, totalElements: 1, totalPages: 1 })
  })

  afterEach(() => api.restore())

  it('lista registros traduzidos e mostra valores anteriores e novos no detalhe', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/auditoria')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Usuário atualizado/ })
    expect(within(row).getByText('ana@adega.test')).toBeInTheDocument()
    await ui.click(within(row).getByRole('button', { name: 'Detalhes' }))

    const dialog = await screen.findByRole('dialog', { name: 'Usuário atualizado' })
    expect(within(dialog).getByText('10.0.0.1')).toBeInTheDocument()
    expect(within(dialog).getByText(/"fullName": "Caio Caixa"/)).toBeInTheDocument()
  })

  it('envia ação e período como instantes do início e fim do dia local', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/auditoria')
    const ui = userEvent.setup()

    await screen.findByRole('row', { name: /Usuário atualizado/ })
    await ui.click(screen.getByRole('combobox', { name: 'Ação' }))
    await ui.click(await screen.findByRole('option', { name: 'Falha de login' }))
    await ui.type(screen.getByLabelText('De'), '2026-10-01')
    await ui.type(screen.getByLabelText('Até'), '2026-10-30')

    await waitFor(() => {
      const params = api.history.get?.filter((r) => r.url === '/audit-logs').at(-1)?.params as Record<string, string>
      expect(params.action).toBe('LOGIN_FAILED')
      expect(params.from).toBe(new Date(2026, 9, 1, 0, 0, 0, 0).toISOString())
      expect(params.to).toBe(new Date(2026, 9, 30, 23, 59, 59, 999).toISOString())
      expect(params.page).toBe(0)
    })
  })
})
