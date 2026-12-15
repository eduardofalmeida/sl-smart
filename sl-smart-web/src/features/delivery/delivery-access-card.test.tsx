import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn, STORE_A } from '@/test/session'

describe('atalho do delivery', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/delivery/settings').reply(200, {
      acceptingOrders: true,
      open: true,
      deliveryEnabled: true,
      pickupEnabled: true,
      minOrderAmount: '0.00',
      prepMinutes: 30,
      serviceFee: '0.00',
      stockDeductOn: 'DELIVER',
      requireAdult: true,
      version: 1,
    })
    api.onGet('/delivery/hours').reply(200, [])
    api.onGet('/delivery/zones').reply(200, [])
    api.onGet('/delivery/couriers').reply(200, [])
    api.onGet('/delivery/coupons').reply(200, [])
    api.onGet('/whatsapp/templates').reply(200, [])
    api.onGet('/whatsapp/integration').reply(200, {})
    api.onGet('/whatsapp/logs').reply(200, [])
    api.onGet('/stores').reply(200, [{
      id: STORE_A.id,
      name: STORE_A.name,
      slug: STORE_A.slug,
      type: STORE_A.type,
      timezone: 'America/Sao_Paulo',
      active: true,
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T10:00:00Z',
      version: 1,
    }])
  })

  afterEach(() => api.restore())

  it('mostra o link do cardápio na configuração do delivery', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery/config')
    const link = await screen.findByRole('link', { name: 'Abrir cardápio' })
    expect(link).toHaveAttribute('href', '/loja/loja-centro')
    expect(await screen.findByLabelText('Endereço público')).toHaveValue('loja-centro')
    expect(screen.getByLabelText('WhatsApp da loja')).toBeInTheDocument()
  })

  it('grava o WhatsApp que o cardápio usa no botão', async () => {
    api.onPut(`/stores/${STORE_A.id}`).reply(200, {
      id: STORE_A.id,
      name: STORE_A.name,
      slug: STORE_A.slug,
      type: STORE_A.type,
      timezone: 'America/Sao_Paulo',
      active: true,
      whatsapp: '11988887777',
      version: 2,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery/config')
    const ui = userEvent.setup()

    await ui.type(await screen.findByLabelText('WhatsApp da loja'), '11988887777')
    await ui.click(screen.getByRole('button', { name: 'Salvar endereço' }))

    await waitFor(() => expect(api.history.put?.some((req) => req.url === `/stores/${STORE_A.id}`)).toBe(true))
    const body = JSON.parse(api.history.put?.find((req) => req.url === `/stores/${STORE_A.id}`)?.data as string)
    expect(body.whatsapp).toBe('(11) 98888-7777')
    expect(body.slug).toBe('loja-centro')
  })
})
