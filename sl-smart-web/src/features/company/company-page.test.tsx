import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'
import type { Company } from './api/company-api'

const COMPANY: Company = {
  id: 't-1',
  legalName: 'Adega Boa Vista LTDA',
  tradeName: 'Adega Boa Vista',
  document: '12ABC34501DE35',
  timezone: 'America/Sao_Paulo',
  locale: 'pt-BR',
  currency: 'BRL',
  status: 'ACTIVE',
  address: { city: 'São Paulo', state: 'SP' },
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 4,
}

describe('tela da empresa', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/company/loyalty').reply(200, { enabled: true, reaisPerPoint: 1, version: 2 })
  })

  afterEach(() => api.restore())

  it('exibe dados reais e salva com a versão carregada', async () => {
    api.onGet('/company').reply(200, COMPANY)
    api.onPut('/company').reply(200, { ...COMPANY, tradeName: 'Adega Nova', version: 5 })
    renderRoutes(buildRoutes({ includeDev: false }), '/empresa')
    const ui = userEvent.setup()

    expect(await screen.findByText('12.ABC.345/01DE-35')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()

    await ui.clear(screen.getByLabelText('Nome fantasia'))
    await ui.type(screen.getByLabelText('Nome fantasia'), 'Adega Nova')
    await ui.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put?.[0]?.data as string)).toEqual({
      legalName: 'Adega Boa Vista LTDA',
      tradeName: 'Adega Nova',
      timezone: 'America/Sao_Paulo',
      address: { city: 'São Paulo', state: 'SP' },
      version: 4,
    })
    expect(await screen.findByText('Dados da empresa atualizados.')).toBeInTheDocument()
  })

  it('orienta a recarregar quando outra pessoa alterou o registro', async () => {
    api.onGet('/company').reply(200, COMPANY)
    api.onPut('/company').reply(409, { code: 'CONCURRENT_MODIFICATION', detail: 'Registro alterado.' })
    renderRoutes(buildRoutes({ includeDev: false }), '/empresa')
    const ui = userEvent.setup()

    await ui.type(await screen.findByLabelText('Razão social'), ' ME')
    await ui.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(
      await screen.findByText('Este registro foi alterado por outra pessoa. Recarregue a página e repita a alteração.'),
    ).toBeInTheDocument()
  })

  it('mostra erro e permite tentar novamente quando a consulta falha', async () => {
    api.onGet('/company').replyOnce(500, { code: 'INTERNAL_ERROR', detail: 'Falha interna.' })
    api.onGet('/company').reply(200, COMPANY)
    renderRoutes(buildRoutes({ includeDev: false }), '/empresa')
    const ui = userEvent.setup()

    expect(await screen.findByText('Falha interna.')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByLabelText('Razão social')).toHaveValue('Adega Boa Vista LTDA')
  })

  it('desliga o programa de pontos e grava o valor de cada ponto', async () => {
    api.onGet('/company').reply(200, COMPANY)
    api.onPut('/company/loyalty').reply(200, { enabled: false, reaisPerPoint: 10, version: 3 })
    renderRoutes(buildRoutes({ includeDev: false }), '/empresa')
    const ui = userEvent.setup()

    expect(await screen.findByRole('checkbox', { name: 'Clientes ganham pontos' })).toBeChecked()
    await ui.click(screen.getByRole('checkbox', { name: 'Clientes ganham pontos' }))
    await ui.clear(screen.getByLabelText('Reais por ponto'))
    await ui.type(screen.getByLabelText('Reais por ponto'), '10')
    await ui.click(screen.getByRole('button', { name: 'Salvar pontos' }))

    await waitFor(() => expect(api.history.put.some((call) => call.url === '/company/loyalty')).toBe(true))
    const call = api.history.put.find((entry) => entry.url === '/company/loyalty')
    expect(JSON.parse(call?.data as string)).toEqual({ enabled: false, reaisPerPoint: 10, version: 2 })
    expect(await screen.findByText('Programa de pontos atualizado.')).toBeInTheDocument()
  })
})
