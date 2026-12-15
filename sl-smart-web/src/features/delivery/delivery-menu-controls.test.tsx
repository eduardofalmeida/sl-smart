import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn, STORE_A } from '@/test/session'

describe('controles de delivery no menu', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/delivery/orders').reply(200, [])
    api.onGet('/delivery/couriers').reply(200, [])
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
  })

  afterEach(() => api.restore())

  it('mostra a flag e o atalho da loja na página de delivery', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery')
    const toggle = await screen.findByRole('switch', { name: 'Delivery aberto' })
    await waitFor(() => expect(toggle).toBeChecked())
    const store = screen.getByRole('link', { name: 'Abrir loja' })
    expect(store).toHaveAttribute('href', `/loja/${STORE_A.slug}`)
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    expect(within(nav).queryByRole('switch', { name: 'Delivery aberto' })).not.toBeInTheDocument()
  })

  it('mostra o interruptor no cabeçalho fora do quadro de delivery', async () => {
    api.onGet('/stores').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const header = await screen.findByRole('banner')
    expect(await within(header).findByRole('switch', { name: 'Delivery aberto' })).toBeInTheDocument()
    expect(within(header).getByText('Adega Boa Vista')).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' })
    expect(within(nav).queryByRole('switch', { name: 'Delivery aberto' })).not.toBeInTheDocument()
  })

  it('fecha o delivery pela flag do menu', async () => {
    api.onPut('/delivery/accepting-orders').reply(200, {
      acceptingOrders: false,
      open: false,
      deliveryEnabled: true,
      pickupEnabled: true,
      minOrderAmount: '0.00',
      prepMinutes: 30,
      serviceFee: '0.00',
      stockDeductOn: 'DELIVER',
      requireAdult: true,
      version: 2,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/delivery')
    const ui = userEvent.setup()
    const toggle = await screen.findByRole('switch', { name: 'Delivery aberto' })
    await ui.click(toggle)
    await waitFor(() => expect(api.history.put?.some((req) => req.url === '/delivery/accepting-orders')).toBe(true))
    const body = JSON.parse(api.history.put?.find((req) => req.url === '/delivery/accepting-orders')?.data as string)
    expect(body).toEqual({ acceptingOrders: false, version: 1 })
    await waitFor(() => expect(toggle).not.toBeChecked())
  })
})
