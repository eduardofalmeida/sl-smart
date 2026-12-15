import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'

const STORE = {
  slug: 'centro',
  name: 'Adega Centro',
  type: 'ADEGA',
  phone: '11999990000',
  whatsapp: '11999990000',
  timezone: 'America/Sao_Paulo',
  primaryColor: '#ffc107',
  logoUrl: '/api/v1/public/media/loja-lg.jpg',
  open: true,
  deliveryEnabled: true,
  pickupEnabled: true,
  minOrderAmount: '30.00',
  prepMinutes: 25,
  serviceFee: '0',
  requireAdult: false,
  hours: [{ weekday: 6, openTime: '18:00:00', closeTime: '23:30:00', closed: false }],
  address: { street: 'Rua das Flores', number: '10', district: 'Centro', city: 'São Paulo', state: 'SP' },
  paymentMethods: [],
}

describe('vitrine pública', () => {
  let api: MockAdapter

  beforeEach(() => {
    sessionStorage.clear()
    api = new MockAdapter(apiClient)
    api.onGet('/public/stores/centro').reply(200, STORE)
    api.onGet('/public/stores/centro/categories').reply(200, [{ id: 'c1', name: 'Vinhos', active: true }])
    api.onGet('/public/stores/centro/menu').reply(200, {
      content: [
        {
          variantId: 'v-1',
          productId: 'p-1',
          productName: 'Malbec',
          displayName: 'Malbec',
          barcodes: [],
          type: 'STANDARD',
          unit: 'UN',
          ageRestricted: true,
          sendToKitchen: false,
          price: '48.00',
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    })
  })

  afterEach(() => api.restore())

  it('aplica o tema escuro escolhido pela loja', async () => {
    api.reset()
    api.onGet('/public/stores/centro').reply(200, { ...STORE, storefrontTheme: 'DARK' })
    api.onGet('/public/stores/centro/categories').reply(200, [])
    api.onGet('/public/stores/centro/menu').reply(200, {
      content: [],
      page: 0,
      size: 100,
      totalElements: 0,
      totalPages: 0,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')
    expect(await screen.findByRole('heading', { name: 'Adega Centro' })).toBeInTheDocument()
    expect(document.documentElement).toHaveClass('dark')
  })

  it('mostra a loja aberta, o endereço e filtra por botão de categoria', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')
    const ui = userEvent.setup()

    expect(await screen.findByRole('heading', { name: 'Adega Centro' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Adega Centro' })).toHaveAttribute('src', '/api/v1/public/media/loja-lg.jpg')
    expect(screen.getByText('Loja aberta')).toHaveClass('text-success')
    expect(screen.getAllByText(/Rua das Flores, 10/).length).toBeGreaterThan(0)
    const wa = screen.getAllByRole('link', { name: 'WhatsApp da loja' })
    expect(wa.length).toBeGreaterThan(1)
    for (const link of wa) expect(link).toHaveAttribute('href', 'https://wa.me/5511999990000')
    expect(screen.getByRole('contentinfo')).toBeInTheDocument()
    expect(screen.getByText('Malbec')).toBeInTheDocument()

    const wines = screen.getByRole('tab', { name: 'Vinhos' })
    expect(wines).toHaveAttribute('aria-selected', 'false')
    await ui.click(wines)
    expect(wines).toHaveAttribute('aria-selected', 'true')
    await waitFor(() =>
      expect(api.history.get?.some((req) => req.url === '/public/stores/centro/menu' && req.params?.categoryId === 'c1')).toBe(true),
    )
  })

  it('não mostra o WhatsApp quando a loja não tem número', async () => {
    api.onGet('/public/stores/centro').reply(200, { ...STORE, phone: '', whatsapp: '' })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')

    expect(await screen.findByRole('heading', { name: 'Adega Centro' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'WhatsApp da loja' })).not.toBeInTheDocument()
  })

  it('completa o endereço ao digitar o CEP', async () => {
    api.onGet('/public/cep/01310100').reply(200, {
      zipCode: '01310-100',
      street: 'Avenida Paulista',
      complement: '',
      district: 'Bela Vista',
      city: 'São Paulo',
      state: 'SP',
    })
    api.onPost('/public/stores/centro/quote').reply(200, {
      fulfillment: 'DELIVERY',
      open: true,
      subtotal: '48.00',
      discountAmount: '0',
      deliveryFee: '5.00',
      serviceFee: '0',
      total: '53.00',
      minOrderAmount: '30.00',
      etaMinutes: 40,
    })
    sessionStorage.setItem(
      'slsmart.cart.centro',
      JSON.stringify([{ variantId: 'v-1', quantity: '1', addonIds: [], displayName: 'Malbec', unitPrice: '48.00' }]),
    )
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Finalizar' }))
    const cep = await screen.findByLabelText('CEP')
    await ui.type(cep, '01310100')

    expect(cep).toHaveValue('01310-100')
    expect(await screen.findByDisplayValue('Avenida Paulista')).toBeInTheDocument()
    expect(screen.getByLabelText('Bairro')).toHaveValue('Bela Vista')
    expect(screen.getByLabelText('Cidade')).toHaveValue('São Paulo')
    expect(screen.getByLabelText('UF')).toHaveValue('SP')
  })

  it('mostra a loja fechada e deixa o cardápio só para consulta', async () => {
    api.onGet('/public/stores/centro').reply(200, { ...STORE, open: false })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')

    expect(await screen.findByText('Loja fechada')).toHaveClass('text-destructive')
    expect(screen.getByText('Loja fechada. O cardápio fica só para consulta.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Malbec/ })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Dados' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Pagamento' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Finalizar' })).toBeDisabled()
  })

  it('atualiza aberto e fechado assim que o delivery muda em outra aba', async () => {
    const listeners: Array<(data: unknown) => void> = []
    class Channel {
      onmessage: ((event: MessageEvent) => void) | null = null
      constructor() {
        listeners.push((data) => this.onmessage?.({ data } as MessageEvent))
      }
      postMessage() {}
      close() {}
    }
    vi.stubGlobal('BroadcastChannel', Channel)
    let open = true
    api.resetHandlers()
    api.onGet('/public/stores/centro').reply(() => [200, { ...STORE, open }])
    api.onGet('/public/stores/centro/categories').reply(200, [{ id: 'c1', name: 'Vinhos', active: true }])
    api.onGet('/public/stores/centro/menu').reply(200, {
      content: [
        {
          variantId: 'v-1',
          productId: 'p-1',
          productName: 'Malbec',
          displayName: 'Malbec',
          barcodes: [],
          type: 'STANDARD',
          unit: 'UN',
          ageRestricted: true,
          sendToKitchen: false,
          price: '48.00',
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')

    expect(await screen.findByText('Loja aberta')).toHaveClass('text-success')
    open = false
    listeners.forEach((notify) => notify({ slug: 'centro' }))

    expect(await screen.findByText('Loja fechada')).toHaveClass('text-destructive')
    expect(screen.getByRole('button', { name: /Malbec/ })).toBeDisabled()
    vi.unstubAllGlobals()
  })

  it('junta o produto na sacola e só abre o pagamento depois dos dados', async () => {
    api.onGet('/public/stores/centro/items/v-1').reply(200, {
      item: {
        variantId: 'v-1',
        displayName: 'Malbec',
        price: '48.00',
      },
      addonGroups: [],
    })
    api.onPost('/public/stores/centro/quote').reply(200, {
      fulfillment: 'PICKUP',
      open: true,
      subtotal: '48.00',
      discountAmount: '0',
      deliveryFee: '0',
      serviceFee: '0',
      total: '48.00',
      minOrderAmount: '0',
      etaMinutes: 25,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/loja/centro')
    const ui = userEvent.setup()

    const product = await screen.findByRole('button', { name: /Malbec/ })
    await ui.click(product)
    const increase = await screen.findByRole('button', { name: 'Aumentar quantidade' })
    expect(increase.previousElementSibling).toHaveTextContent('1')
    await ui.click(product)
    expect(increase.previousElementSibling).toHaveTextContent('2')

    expect(screen.getByRole('button', { name: 'Pagamento' })).toBeDisabled()
    await ui.click(screen.getByRole('tab', { name: 'Retirada' }))
    await ui.click(screen.getByRole('button', { name: 'Finalizar' }))
    expect(screen.getByRole('button', { name: 'Continuar para pagamento' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Pagamento' })).toBeDisabled()

    await ui.type(screen.getByLabelText('Nome'), 'Ana')
    await ui.type(screen.getByLabelText('WhatsApp'), '11988887777')
    expect(screen.getByRole('button', { name: 'Continuar para pagamento' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Pagamento' })).toBeEnabled()
    await ui.click(screen.getByRole('button', { name: 'Pagamento' }))
    expect(screen.getByRole('button', { name: 'Confirmar pedido' })).toBeInTheDocument()
  })
})
