import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { cashierUser, signIn } from '@/test/session'
import type { StoreItem } from './api/pos-api'

function page<T>(content: T[], totalPages = 1, pageIndex = 0) {
  return { content, page: pageIndex, size: 40, totalElements: content.length, totalPages }
}

const pilsen: StoreItem = {
  variantId: 'v-1',
  productId: 'p-1',
  productName: 'Pilsen',
  displayName: 'Pilsen 600ml',
  barcodes: [],
  type: 'STANDARD',
  unit: 'UN',
  ageRestricted: false,
  sendToKitchen: false,
  price: '8.90',
}

const session = {
  id: 'sess-1',
  storeId: '11111111-1111-4111-8111-111111111111',
  registerId: 'reg-1',
  registerName: 'PDV 1',
  openedBy: 'u',
  openedAt: '2026-10-30T12:00:00Z',
  status: 'OPEN',
  openingFund: '50.00',
  movements: [],
  version: 0,
}

const cash = {
  id: 'pm-cash', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0,
}

function contextOf(favoriteVariantIds: string[] = [], methods = [cash]) {
  return {
    session,
    operator: { hasOperationPin: false, maxDiscountPercent: '10.00' },
    paymentMethods: methods,
    categories: [{ id: 'c-1', name: 'Bebidas' }],
    favoriteVariantIds,
  }
}

function completedSale(change = '1.10') {
  return {
    id: 'sale-1',
    sessionId: 'sess-1',
    number: 'V-1',
    status: 'COMPLETED',
    subtotal: '8.90',
    discountAmount: '0',
    surchargeAmount: '0',
    total: '8.90',
    changeAmount: change,
    items: [{ id: 'i-1', variantId: 'v-1', productId: 'p-1', displayName: 'Pilsen 600ml', quantity: '1', unitPrice: '8.90', addonTotal: '0', lineTotal: '8.90', addons: [] }],
    payments: [{ id: 'pay-1', paymentMethodId: 'pm-cash', kind: 'CASH', amount: '8.90', receivedAmount: '10.00', changeAmount: change, status: 'CONFIRMED' }],
    createdAt: '2026-10-30T12:00:00Z',
  }
}

describe('PDV', () => {
  let api: MockAdapter
  let catalog: StoreItem[]
  let favorites: string[]
  let methods = [cash]
  let addonGroups: unknown[]

  function bind(target: MockAdapter) {
    target.onGet('/pos/context').reply(() => [200, contextOf(favorites, methods)])
    target.onGet('/catalog/store-items').reply((config) => {
      const search = String(config.params?.search ?? '')
      const pageIndex = Number(config.params?.page ?? 0)
      if (search === '789123') {
        const wine: StoreItem = { ...pilsen, variantId: 'v-wine', displayName: 'Vinho', code: '789123', barcodes: ['789123'], price: '40.00' }
        return [200, page([wine])]
      }
      if (pageIndex > 0) {
        const chopp: StoreItem = { ...pilsen, variantId: 'v-2', displayName: 'Chopp', price: '9.00' }
        return [200, page([chopp], 2, pageIndex)]
      }
      return [200, page(catalog, catalog.length > 1 ? 1 : 1)]
    })
    target.onGet(/\/pos\/items\//).reply(() => [200, { item: pilsen, addonGroups }])
    target.onGet('/sales').reply(200, page([]))
    target.onGet('/offline/snapshot').reply(200, {
      generatedAt: '2026-10-30T12:00:00Z',
      storeId: '11111111-1111-4111-8111-111111111111',
      items: [],
      paymentMethods: [],
    })
    target.onGet('/insights/upsell').reply(200, [])
  }

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    catalog = [pilsen]
    favorites = []
    methods = [cash]
    addonGroups = []
    signIn(api)
    bind(api)
  })

  afterEach(() => api.restore())

  async function addPilsen(ui: ReturnType<typeof userEvent.setup>) {
    await ui.click(await screen.findByRole('button', { name: /Pilsen 600ml/ }))
    expect(await screen.findByRole('textbox', { name: 'Qtd.' })).toHaveValue('1')
  }

  it('adiciona item e finaliza venda em dinheiro', async () => {
    api.onPost('/sales').reply(201, completedSale())
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Carrinho' })).toBeInTheDocument()
    await addPilsen(ui)
    expect(screen.queryByText('Item adicionado.')).not.toBeInTheDocument()
    const payButton = screen.getAllByRole('button', { name: 'Pagamento (F8)' }).at(0)
    expect(payButton).toBeDefined()
    await ui.click(payButton!)
    await ui.click(await screen.findByRole('button', { name: 'Finalizar (F10)' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/sales')).toBe(true))
    expect(await screen.findByRole('heading', { name: /Comprovante V-1/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cancelar venda' })).toBeInTheDocument()
    expect(screen.queryByLabelText(/motivo/i)).not.toBeInTheDocument()
    expect(document.querySelector('.print-ticket')).not.toBeNull()
  })

  it('envia o carrinho para uma comanda aberta', async () => {
    api.onGet('/tabs').reply(200, page([
      {
        id: 'tab-1', storeId: 's', type: 'TABLE', status: 'OPEN', number: 'C-10', tableId: 't-1', tableName: 'Mesa 1',
        covers: 2, subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [],
        createdAt: '2026-10-30T12:00:00Z', version: 0,
      },
    ]))
    api.onGet('/dining-tables').reply(200, [])
    api.onGet('/tabs/tab-1').reply(200, {
      id: 'tab-1', storeId: 's', type: 'TABLE', status: 'OPEN', number: 'C-10', tableName: 'Mesa 1',
      covers: 2, subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [],
      createdAt: '2026-10-30T12:00:00Z', version: 0,
    })
    api.onPost('/tabs/tab-1/items').reply(200, {
      id: 'tab-1', storeId: 's', type: 'TABLE', status: 'OPEN', number: 'C-10', tableName: 'Mesa 1',
      covers: 2, subtotal: '8.90', discountAmount: '0', surchargeAmount: '0', total: '8.90',
      items: [{
        id: 'ti-1', variantId: 'v-1', productId: 'p-1', displayName: 'Pilsen 600ml', quantity: '1',
        unitPrice: '8.90', addonTotal: '0', lineTotal: '8.90', status: 'PENDING', sendToKitchen: false,
        alerted: false, billed: false, addons: [],
      }],
      createdAt: '2026-10-30T12:00:00Z', version: 1,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    await ui.click(screen.getAllByRole('button', { name: 'Adicionar à comanda' })[0]!)
    expect(await screen.findByRole('dialog', { name: 'Adicionar à comanda' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /C-10/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    const posted = api.history.post.find((req) => req.url === '/tabs/tab-1/items')
    expect(JSON.parse(posted?.data as string).addonIds).toEqual([])
    expect(await screen.findByText(/Itens adicionados à comanda C-10/)).toBeInTheDocument()
    expect(screen.getByText('Nenhum item no carrinho')).toBeInTheDocument()
  })

  it('lança pelo código exato mesmo fora da página visível', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    const search = await screen.findByRole('textbox', { name: 'Buscar' })
    await ui.type(search, '789123{Enter}')
    expect(await screen.findByText('Vinho')).toBeInTheDocument()
    expect(await screen.findByRole('textbox', { name: 'Qtd.' })).toHaveValue('1')
  })

  it('filtra favoritos já carregados', async () => {
    favorites = ['v-1']
    catalog = [pilsen, { ...pilsen, variantId: 'v-2', displayName: 'Chopp', price: '9.00' }]
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    expect(await screen.findByRole('button', { name: /Chopp/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('tab', { name: 'Favoritos' }))
    expect(screen.getByRole('button', { name: /Pilsen 600ml/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Chopp/ })).not.toBeInTheDocument()
  })

  it('pede o adicional obrigatório antes de lançar', async () => {
    addonGroups = [{
      id: 'g-1', name: 'Ponto', minSelect: 1, maxSelect: 1,
      options: [{ id: 'a-1', name: 'Mal passada', price: '2.00', active: true }],
    }]
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: /Pilsen 600ml/ }))
    expect(await screen.findByRole('dialog', { name: 'Pilsen 600ml' })).toBeInTheDocument()
    expect(screen.getByText('Nenhum item no carrinho')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Adicionar ao carrinho' })).toBeDisabled()
    await ui.click(screen.getByRole('checkbox', { name: /Mal passada/ }))
    await ui.click(screen.getByRole('button', { name: 'Adicionar ao carrinho' }))
    expect(await screen.findByText('Mal passada')).toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Qtd.' })).toHaveValue('1')
  })

  it('altera a quantidade e remove a linha no menos', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    const qty = screen.getByRole('textbox', { name: 'Qtd.' })
    await ui.type(qty, '{Backspace}4')
    expect(qty).toHaveValue('4')
    await ui.click(screen.getByRole('button', { name: 'Diminuir quantidade' }))
    expect(qty).toHaveValue('3')
    await ui.clear(qty)
    await ui.tab()
    expect(screen.getByText('Nenhum item no carrinho')).toBeInTheDocument()
  })

  it('não oferece outra página quando o catálogo cabe numa', async () => {
    catalog = [pilsen]
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    expect(await screen.findByRole('button', { name: /Pilsen 600ml/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mostrar mais' })).not.toBeInTheDocument()
  })

  it('carrega mais produtos quando a listagem tem outra página', async () => {
    api.restore()
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/pos/context').reply(200, contextOf())
    api.onGet('/catalog/store-items').reply((config) => {
      const pageIndex = Number(config.params?.page ?? 0)
      if (pageIndex > 0) {
        return [200, page([{ ...pilsen, variantId: 'v-2', displayName: 'Chopp', price: '9.00' }], 2, 1)]
      }
      return [200, page([pilsen], 2, 0)]
    })
    api.onGet(/\/pos\/items\//).reply(200, { item: pilsen, addonGroups: [] })
    api.onGet('/sales').reply(200, page([]))
    api.onGet('/offline/snapshot').reply(200, { generatedAt: '2026-10-30T12:00:00Z', storeId: 's', items: [], paymentMethods: [] })
    api.onGet('/insights/upsell').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Mostrar mais' }))
    expect(await screen.findByRole('button', { name: /Chopp/ })).toBeInTheDocument()
  })

  it('envia o pagamento uma única vez', async () => {
    api.onPost('/sales').reply(201, completedSale())
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    await ui.click(screen.getAllByRole('button', { name: 'Pagamento (F8)' })[0]!)
    const form = await screen.findByRole('button', { name: 'Finalizar (F10)' })
    form.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    const payForm = document.getElementById('pos-pay-form')
    payForm?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    payForm?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    await waitFor(() => expect(api.history.post.filter((req) => req.url === '/sales')).toHaveLength(1))
  })

  it('não bloqueia a próxima venda quando não há troco nem PIX', async () => {
    api.onPost('/sales').reply(201, completedSale('0.00'))
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    await ui.click(screen.getAllByRole('button', { name: 'Pagamento (F8)' })[0]!)
    await ui.click(await screen.findByRole('button', { name: 'Finalizar (F10)' }))
    expect(await screen.findByText('V-1 · R$ 8,90')).toBeInTheDocument()
    expect(screen.queryByRole('dialog', { name: /Comprovante/ })).not.toBeInTheDocument()
    expect(document.querySelector('.print-ticket')).not.toBeNull()
    expect(screen.getByRole('button', { name: 'Cancelar venda' })).toBeInTheDocument()
  })

  it('pede o cliente antes de lançar fiado', async () => {
    methods = [cash, { id: 'pm-credit', name: 'Fiado', kind: 'STORE_CREDIT', opensDrawer: false, requiresConfirmation: false, active: true, sortOrder: 5, version: 0 }]
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    await ui.click(screen.getAllByRole('button', { name: 'Pagamento (F8)' })[0]!)
    await ui.click(await screen.findByRole('button', { name: 'Fiado' }))
    expect(await screen.findByText('Informe o cliente para vender no fiado.')).toBeInTheDocument()
    expect(api.history.post.filter((req) => req.url === '/sales')).toHaveLength(0)
    await waitFor(() => expect(document.activeElement).toHaveAttribute('data-pos', 'customer'))
  })

  it('esconde o cancelamento da venda concluída sem permissão', async () => {
    api.restore()
    api = new MockAdapter(apiClient)
    signIn(api, cashierUser())
    bind(api)
    api.onPost('/sales').reply(201, completedSale())
    renderRoutes(buildRoutes({ includeDev: false }), '/pdv')
    const ui = userEvent.setup()
    await addPilsen(ui)
    await ui.click(screen.getAllByRole('button', { name: 'Pagamento (F8)' })[0]!)
    await ui.click(await screen.findByRole('button', { name: 'Finalizar (F10)' }))
    expect(await screen.findByRole('heading', { name: /Comprovante V-1/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancelar venda' })).not.toBeInTheDocument()
  })
})
