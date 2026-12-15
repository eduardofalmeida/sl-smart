import { screen } from '@testing-library/react'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { platformAdminUser, signIn } from '@/test/session'

describe('auditoria da plataforma', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api, platformAdminUser())
    api.onGet('/platform/audit-logs').reply(200, {
      content: [
        {
          id: 'a-1',
          createdAt: '2026-11-03T12:00:00Z',
          action: 'TENANT_CREATED',
          actorType: 'PLATFORM_ADMIN',
          entityType: 'TENANT',
          tenantId: 't-1',
          tenantName: 'Adega Boa Vista',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    })
  })

  afterEach(() => api.restore())

  it('mostra o fato e a empresa, sem o JSON nem o IP', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/auditoria')
    expect(await screen.findByText('Empresa cadastrada')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Adega Boa Vista' })).toHaveAttribute('href', '/plataforma/empresas/t-1')
    expect(screen.queryByText('Endereço IP')).not.toBeInTheDocument()
    expect(screen.queryByText('Valor anterior')).not.toBeInTheDocument()
  })
})