import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const TOKEN = 'k7Xq2b9Lr0Ztu4WmN8pQe1sVy6cHd3fJgA5iKoB'
const burger = {
  variantId: 'v-1', productId: 'p-1', productName: 'X-Burger', displayName: 'X-Burger', barcodes: [], type: 'STANDARD',
  unit: 'UN', ageRestricted: false, sendToKitchen: true, price: '32.00', categoryName: 'Lanches',
}

describe('totem pelo link do dispositivo', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
  })

  afterEach(() => api.restore())

  it('monta o pedido sem login e mostra o número para pagar no caixa', async () => {
    api.onGet(`/public/kiosk/${TOKEN}`).reply(200, { storeName: 'Lanchonete', deviceName: 'Totem da entrada', items: [burger] })
    api.onPost(`/public/kiosk/${TOKEN}/orders`).reply(201, { number: 'C-12', guestName: 'Joana', total: '64.00', items: 1 })
    renderRoutes(buildRoutes({ includeDev: false }), `/totem/${TOKEN}`)
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Lanchonete' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Lanches' })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: /X-Burger/ }))
    const cart = screen.getByRole('complementary', { name: 'Seu pedido' })
    await ui.click(within(cart).getByRole('button', { name: 'Mais um X-Burger' }))
    expect(within(cart).getByText('R$ 64,00')).toBeInTheDocument()
    const place = within(cart).getByRole('button', { name: 'Fazer pedido' })
    expect(place).toBeDisabled()
    await ui.type(within(cart).getByLabelText('Seu nome'), 'Joana')
    await ui.click(place)

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    const request = api.history.post[0]
    expect(JSON.parse(request?.data as string)).toEqual({ guestName: 'Joana', items: [{ variantId: 'v-1', quantity: '2' }] })
    expect(request?.headers?.['Idempotency-Key']).toBeTruthy()
    expect(request?.headers?.Authorization).toBeUndefined()
    expect(await screen.findByRole('heading', { name: 'C-12' })).toBeInTheDocument()
    expect(screen.getByText('Pague R$ 64,00 no caixa informando este número.')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Novo pedido' }))
    expect(await screen.findByRole('heading', { name: 'Lanchonete' })).toBeInTheDocument()
  })

  it('avisa quando o link foi revogado', async () => {
    api.onGet(`/public/kiosk/${TOKEN}`).reply(404, { status: 404, code: 'RESOURCE_NOT_FOUND', detail: 'Totem não encontrado.' })
    renderRoutes(buildRoutes({ includeDev: false }), `/totem/${TOKEN}`)
    expect(await screen.findByRole('heading', { name: 'Totem indisponível' })).toBeInTheDocument()
  })
})

describe('gestão de totens', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/kiosk/devices').reply(200, [
      { id: 'd-1', name: 'Balcão', active: true, createdAt: '2026-12-01T10:00:00Z' },
      { id: 'd-2', name: 'Antigo', active: false, createdAt: '2026-11-01T10:00:00Z', revokedAt: '2026-11-20T10:00:00Z' },
    ])
  })

  afterEach(() => api.restore())

  it('gera o link uma vez e revoga com confirmação', async () => {
    api.onPost('/kiosk/devices').reply(201, { id: 'd-3', name: 'Totem da entrada', active: true, createdAt: '2026-12-16T10:00:00Z', token: TOKEN })
    api.onPost('/kiosk/devices/d-1/revoke').reply(200, { id: 'd-1', name: 'Balcão', active: false, createdAt: '2026-12-01T10:00:00Z' })
    renderRoutes(buildRoutes({ includeDev: false }), '/totens')
    const ui = userEvent.setup()
    expect((await screen.findAllByText('Revogado')).length).toBeGreaterThan(0)
    await ui.click(screen.getByRole('button', { name: 'Novo totem' }))
    const form = await screen.findByRole('dialog', { name: 'Novo totem' })
    await ui.type(within(form).getByLabelText('Nome'), 'Totem da entrada')
    await ui.click(within(form).getByRole('button', { name: 'Gerar link' }))
    const link = await screen.findByRole('dialog', { name: 'Link do Totem da entrada' })
    expect(within(link).getByLabelText('Link do totem')).toHaveValue(`${window.location.origin}/totem/${TOKEN}`)
    await ui.click(within(link).getAllByRole('button', { name: 'Fechar' })[0] as HTMLElement)

    await ui.click(screen.getAllByRole('button', { name: 'Revogar Balcão' })[0] as HTMLElement)
    const confirm = await screen.findByRole('alertdialog')
    await ui.click(within(confirm).getByRole('button', { name: 'Revogar' }))
    await waitFor(() => expect(api.history.post.some((call) => call.url === '/kiosk/devices/d-1/revoke')).toBe(true))
  })
})
