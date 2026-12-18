import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const tab = {
  id: 'tab-1',
  type: 'TABLE',
  status: 'OPEN',
  number: 'C-1',
  tableId: 't-1',
  tableName: 'Mesa 1',
  covers: 2,
  subtotal: '49.90',
  discountAmount: '0',
  surchargeAmount: '0',
  total: '49.90',
  items: [{
    id: 'i-1', variantId: 'v-dish', productId: 'p-1', displayName: 'Picanha', quantity: '1',
    unitPrice: '49.90', addonTotal: '0', lineTotal: '49.90', status: 'PENDING', sendToKitchen: true,
    alerted: false, billed: false, addons: [],
  }],
  createdAt: '2026-10-30T12:00:00Z',
  version: 0,
}

const freeFloor = [
  { id: 't-1', storeId: 's', name: 'Mesa 1', seats: 4, status: 'OCCUPIED', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-2', storeId: 's', name: 'Mesa 2', seats: 2, status: 'FREE', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-3', storeId: 's', name: 'Mesa 3', seats: 6, status: 'RESERVED', posX: 0, posY: 0, active: true, version: 0 },
  { id: 't-4', storeId: 's', name: 'Mesa 4', seats: 4, status: 'OCCUPIED', posX: 0, posY: 0, active: true, version: 0 },
]

describe('comanda', () => {
  let api: MockAdapter
  let floor: typeof freeFloor
  let current: Record<string, unknown>

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    floor = []
    api.onGet('/dining-tables').reply(() => [200, floor])
    current = tab
    api.onGet('/tabs/tab-1').reply(() => [200, current])
    api.onGet('/catalog/store-items').reply(200, {
      content: [{ variantId: 'v-drink', productId: 'p-2', productName: 'Pilsen', displayName: 'Pilsen', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' }],
      page: 0, size: 40, totalElements: 1, totalPages: 1,
    })
    api.onGet('/pos/categories').reply(200, [
      { id: 'cat-drinks', name: 'Bebidas', parentId: null },
      { id: 'cat-burgers', name: 'Lanches', parentId: null },
    ])
    api.onGet('/pos/items/v-drink').reply(200, { item: { variantId: 'v-drink' }, addonGroups: [] })
    api.onGet('/payment-methods').reply(200, [
      { id: 'pm-cash', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0 },
    ])
  })

  afterEach(() => api.restore())

  it('lança bebida, envia prato e fecha a conta', async () => {
    api.onPost('/tabs/tab-1/items').reply(200, tab)
    api.onPost('/tabs/tab-1/send').reply(200, { ...tab, items: [{ ...tab.items[0], status: 'SENT' }] })
    api.onPost('/tabs/tab-1/close').reply(200, { ...tab, status: 'CLOSED' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /^Pilsen/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    const launched = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/items')?.data as string)
    expect(launched).toEqual({ variantId: 'v-drink', quantity: '1', addonIds: [] })
    await ui.click(screen.getByRole('button', { name: 'Enviar à cozinha' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/send')).toBe(true))
    await ui.click(screen.getByRole('button', { name: 'Fechar conta' }))
    await ui.click(await screen.findByRole('button', { name: 'Dinheiro' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/close')).toBe(true))
  })

  it('filtra o cardápio da comanda por categoria e mostra a foto', async () => {
    api.onGet('/catalog/store-items').reply((config) => [200, {
      content: config.params?.categoryId === 'cat-burgers'
        ? [{ variantId: 'v-burger', productId: 'p-3', productName: 'X-Bacon', displayName: 'X-Bacon', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: true, price: '32.00', thumbnailUrl: '/media/x-bacon.webp' }]
        : [{ variantId: 'v-drink', productId: 'p-2', productName: 'Pilsen', displayName: 'Pilsen', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: false, price: '8.90' }],
      page: 0, size: 40, totalElements: 1, totalPages: 1,
    }])
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('button', { name: /^Pilsen/ })).toBeInTheDocument()
    await ui.click(await screen.findByRole('tab', { name: 'Lanches' }))
    const burger = await screen.findByRole('button', { name: /^X-Bacon/ })
    expect(burger.querySelector('img')).toHaveAttribute('src', '/media/x-bacon.webp')
    expect(screen.queryByRole('button', { name: /^Pilsen/ })).not.toBeInTheDocument()
    expect(api.history.get.some((req) => req.url === '/catalog/store-items' && req.params?.categoryId === 'cat-burgers')).toBe(true)
  })

  it('pede o complemento obrigatório e envia observação para a cozinha', async () => {
    api.onGet('/catalog/store-items').reply(200, {
      content: [{ variantId: 'v-burger', productId: 'p-3', productName: 'X-Bacon', displayName: 'X-Bacon', barcodes: [], type: 'STANDARD', unit: 'UN', ageRestricted: false, sendToKitchen: true, price: '32.00' }],
      page: 0, size: 40, totalElements: 1, totalPages: 1,
    })
    api.onGet('/pos/items/v-burger').reply(200, {
      item: { variantId: 'v-burger' },
      addonGroups: [{
        id: 'g-point', name: 'Ponto da carne', minSelect: 1, maxSelect: 1,
        options: [
          { id: 'a-rare', name: 'Mal passada', price: '0.00', active: true },
          { id: 'a-well', name: 'Bem passada', price: '0.00', active: true },
        ],
      }],
    })
    api.onPost('/tabs/tab-1/items').reply(200, tab)
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: /^X-Bacon/ }))
    const dialog = await screen.findByRole('dialog', { name: 'X-Bacon' })
    const confirm = screen.getByRole('button', { name: 'Lançar na comanda' })
    expect(confirm).toBeDisabled()
    await ui.click(screen.getByRole('checkbox', { name: /Bem passada/ }))
    await ui.type(screen.getByLabelText('Observação'), 'sem cebola')
    expect(dialog).toBeInTheDocument()
    await ui.click(confirm)
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/items')?.data as string)
    expect(body).toEqual({ variantId: 'v-burger', quantity: '1', addonIds: ['a-well'], notes: 'sem cebola' })
  })

  it('abre complementos opcionais e observação pelo botão de opções', async () => {
    api.onPost('/tabs/tab-1/items').reply(200, tab)
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Complementos e observação de Pilsen' }))
    expect(await screen.findByRole('dialog', { name: 'Pilsen' })).toHaveTextContent('Inclua uma observação para a cozinha')
    await ui.type(screen.getByLabelText('Observação'), 'bem gelada')
    await ui.click(screen.getByRole('button', { name: 'Lançar na comanda' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/items')?.data as string)
    expect(body).toEqual({ variantId: 'v-drink', quantity: '1', addonIds: [], notes: 'bem gelada' })
  })

  it('oferece "Sem X" com os ingredientes da ficha técnica', async () => {
    api.onGet('/pos/items/v-drink').reply(200, { item: { variantId: 'v-drink' }, addonGroups: [], ingredients: ['Cebola', 'Tomate'] })
    api.onPost('/tabs/tab-1/items').reply(200, tab)
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Complementos e observação de Pilsen' }))
    await screen.findByRole('dialog', { name: 'Pilsen' })
    await ui.click(screen.getByRole('button', { name: 'Sem cebola' }))
    await ui.click(screen.getByRole('button', { name: 'Sem tomate' }))
    expect(screen.getByRole('button', { name: 'Sem cebola' })).toHaveAttribute('aria-pressed', 'true')
    await ui.click(screen.getByRole('button', { name: 'Sem tomate' }))
    await ui.click(screen.getByRole('button', { name: 'Lançar na comanda' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/items')?.data as string)
    expect(body.notes).toBe('Sem cebola')
  })

  it('mostra complementos e observação dos itens lançados', async () => {
    api.onGet('/tabs/tab-1').reply(200, {
      ...tab,
      items: [{ ...tab.items[0], notes: 'sem sal', addons: [{ addonId: 'a-1', name: 'Farofa', price: '3.00' }] }],
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const list = await screen.findByText('Farofa')
    expect(list).toBeInTheDocument()
    expect(screen.getAllByText('Observação: sem sal').length).toBeGreaterThan(0)
  })

  it('busca cliente por telefone, vincula e remove da comanda', async () => {
    api.onGet('/customers').reply(200, {
      content: [{ id: 'cus-1', name: 'Ana Souza', phoneHint: '(**) *****-7777', active: true }],
      page: 0, size: 8, totalElements: 1, totalPages: 1,
    })
    api.onPut('/tabs/tab-1/customer').reply((config) => {
      const body = JSON.parse(config.data as string) as { customerId: string | null }
      return [200, body.customerId ? { ...tab, customerId: 'cus-1', customerName: 'Ana Souza' } : tab]
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByText('Sem cliente vinculado')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Vincular cliente' }))
    const dialog = await screen.findByRole('dialog', { name: 'Vincular cliente' })
    const link = within(dialog).getByRole('button', { name: 'Vincular cliente' })
    expect(link).toBeDisabled()
    await ui.type(within(dialog).getByLabelText('Cliente'), '7777')
    await ui.click(await within(dialog).findByRole('button', { name: /Ana Souza/ }))
    await ui.click(link)
    await waitFor(() => expect(api.history.put.some((req) => req.url === '/tabs/tab-1/customer')).toBe(true))
    expect(JSON.parse(api.history.put[0]?.data as string)).toEqual({ customerId: 'cus-1' })
    expect(api.history.get.some((req) => req.url === '/customers' && req.params?.search === '7777')).toBe(true)
    expect(await screen.findByText('Ana Souza')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Remover cliente' }))
    await waitFor(() => expect(api.history.put).toHaveLength(2))
    expect(JSON.parse(api.history.put[1]?.data as string)).toEqual({ customerId: null })
    expect(await screen.findByText('Sem cliente vinculado')).toBeInTheDocument()
  })

  it('cadastra cliente na comanda e mostra o erro de CPF do servidor', async () => {
    api.onPost('/customers/quick').replyOnce(400, {
      code: 'VALIDATION_ERROR', title: 'Dados inválidos', status: 400, detail: 'Informe um CPF válido.',
      details: [{ field: 'document', message: 'Informe um CPF válido.', code: 'Invalid' }],
    })
    api.onPost('/customers/quick').replyOnce(201, { id: 'cus-2', name: 'Bia', active: true })
    api.onPut('/tabs/tab-1/customer').reply(200, { ...tab, customerId: 'cus-2', customerName: 'Bia' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Vincular cliente' }))
    const dialog = await screen.findByRole('dialog', { name: 'Vincular cliente' })
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar cliente' }))
    await ui.type(within(dialog).getByLabelText('Nome'), 'Bia')
    await ui.type(within(dialog).getByLabelText('Telefone'), '11977776666')
    await ui.type(within(dialog).getByLabelText('CPF (opcional)'), '11111111111')
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar e vincular' }))
    expect(await within(dialog).findByText('Informe um CPF válido.')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('CPF (opcional)')).toHaveAttribute('aria-invalid', 'true')
    await ui.clear(within(dialog).getByLabelText('CPF (opcional)'))
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar e vincular' }))
    await waitFor(() => expect(api.history.put.some((req) => req.url === '/tabs/tab-1/customer')).toBe(true))
    expect(JSON.parse(api.history.post.filter((req) => req.url === '/customers/quick')[1]?.data as string))
      .toEqual({ name: 'Bia', phone: '11977776666' })
    expect(JSON.parse(api.history.put[0]?.data as string)).toEqual({ customerId: 'cus-2' })
    expect(await screen.findByText('Bia')).toBeInTheDocument()
  })

  it('prepara cupom simples e dispara impressão da conta', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    const ticket = document.querySelector('.print-ticket')
    expect(ticket).not.toBeNull()
    expect(ticket).toHaveTextContent('PRÉ-CONTA')
    expect(ticket).toHaveTextContent('Picanha')
    expect(ticket).toHaveTextContent('TOTAL')
    await ui.click(screen.getByRole('button', { name: 'Imprimir conta' }))
    expect(print).toHaveBeenCalled()
    print.mockRestore()
  })

  it('mostra a taxa de serviço e só remove com motivo', async () => {
    const withFee = {
      ...tab,
      subtotal: '100.00',
      serviceFeePercent: '10.00',
      serviceFeeWaived: false,
      serviceFeeAmount: '8.00',
      total: '108.00',
      items: [
        { ...tab.items[0], lineTotal: '80.00' },
        { ...tab.items[0], id: 'i-2', displayName: 'Couvert', lineTotal: '20.00', serviceFeeExempt: true },
      ],
    }
    current = withFee
    api.onPut('/tabs/tab-1/service-fee').reply(200, {
      ...withFee, serviceFeeWaived: true, serviceFeeReason: 'Demora', serviceFeeAmount: '0.00', total: '100.00',
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()

    // Uma linha no resumo da comanda e outra na pré-conta impressa.
    expect(await screen.findAllByText('Serviço (10%)')).toHaveLength(2)
    expect(screen.getAllByText('R$ 108,00').length).toBeGreaterThan(0)
    const ticket = document.querySelector('.print-ticket')
    expect(ticket).toHaveTextContent('Serviço (10%)')
    expect(ticket).toHaveTextContent('R$ 8,00')

    await ui.click(screen.getByRole('button', { name: 'Remover' }))
    const dialog = await screen.findByRole('dialog', { name: 'Remover taxa de serviço' })
    const confirm = within(dialog).getByRole('button', { name: 'Remover' })
    expect(confirm).toBeDisabled()
    await ui.type(within(dialog).getByLabelText('Motivo'), '  Demora  ')
    await ui.click(confirm)
    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put[0]?.data as string)).toEqual({ waived: true, reason: 'Demora' })
    expect(await screen.findByText(/Serviço \(10%\) · removida/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reativar' })).toBeInTheDocument()
  })

  it('não mostra taxa quando a comanda foi aberta sem ela', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    expect(screen.queryByText(/Serviço \(/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Remover' })).not.toBeInTheDocument()
  })

  it('transfere a comanda para outra mesa, inclusive ocupada', async () => {
    floor = freeFloor
    api.onPost('/tabs/tab-1/transfer').reply(200, { ...tab, tableId: 't-2', tableName: 'Mesa 2' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Mais ações' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Transferir' }))
    const dialog = await screen.findByRole('dialog', { name: 'Transferir' })
    expect(dialog).toHaveTextContent('A comanda C-1 sai de Mesa 1')
    expect(screen.getByRole('button', { name: /Mesa 2/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Mesa 3/ })).toBeInTheDocument()
    // Mesa ocupada recebe a comanda e passa a ter mais uma (D-125).
    expect(screen.getByRole('button', { name: /Mesa 4/ })).toHaveTextContent('Ocupada')
    expect(screen.queryByRole('button', { name: /Mesa 1/ })).not.toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: /Mesa 2/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/transfer')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/transfer')?.data as string)
    expect(body).toEqual({ tableId: 't-2' })
  })

  it('avisa quando não há mesa para receber a comanda', async () => {
    floor = [freeFloor[0]!]
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Mais ações' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Transferir' }))
    expect(await screen.findByText('Não há outra mesa ativa para receber esta comanda.')).toBeInTheDocument()
  })

  it('move itens selecionados para outra comanda da mesma mesa', async () => {
    floor = [
      {
        ...freeFloor[0]!,
        openTabCount: 2,
        openTotal: '58.80',
        openTabs: [
          { id: 'tab-1', number: 'C-1', guestName: 'João', status: 'OPEN', total: '49.90' },
          { id: 'tab-2', number: 'C-2', guestName: 'Maria', status: 'OPEN', total: '8.90' },
        ],
      } as (typeof freeFloor)[number],
    ]
    api.onPost('/tabs/tab-1/items/move').reply(200, { ...tab, items: [] })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas/tab-1')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
    await ui.click(screen.getByRole('checkbox', { name: /Picanha/ }))
    await ui.click(screen.getByRole('button', { name: 'Mais ações' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Mover itens' }))
    const dialog = await screen.findByRole('dialog', { name: 'Mover itens para outra comanda' })
    expect(dialog).toHaveTextContent('1 item(ns) da comanda C-1')
    expect(within(dialog).queryByRole('button', { name: /João/ })).not.toBeInTheDocument()
    await ui.click(within(dialog).getByRole('button', { name: /Maria/ }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs/tab-1/items/move')).toBe(true))
    const body = JSON.parse(api.history.post.find((req) => req.url === '/tabs/tab-1/items/move')?.data as string)
    expect(body).toEqual({ targetTabId: 'tab-2', itemIds: ['i-1'] })
  })
})
