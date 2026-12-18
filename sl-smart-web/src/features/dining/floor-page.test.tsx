import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('comandas — mapa', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/dining-tables').reply(200, [
      { id: 't-1', storeId: 's', name: 'Mesa 1', seats: 4, status: 'FREE', posX: 40, posY: 40, active: true, version: 0 },
    ])
  })

  afterEach(() => api.restore())

  it('abre mesa livre e navega para a comanda', async () => {
    api.onPost('/tabs').reply(201, {
      id: 'tab-1',
      type: 'TABLE',
      status: 'OPEN',
      number: 'C-1',
      tableId: 't-1',
      tableName: 'Mesa 1',
      covers: 2,
      subtotal: '0',
      discountAmount: '0',
      surchargeAmount: '0',
      total: '0',
      items: [],
      createdAt: '2026-10-30T12:00:00Z',
      version: 0,
    })
    api.onGet('/tabs/tab-1').reply(200, {
      id: 'tab-1', type: 'TABLE', status: 'OPEN', number: 'C-1', tableName: 'Mesa 1', covers: 2,
      subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [], createdAt: '2026-10-30T12:00:00Z', version: 0,
    })
    api.onGet('/catalog/store-items').reply(200, { content: [], page: 0, size: 40, totalElements: 0, totalPages: 0 })
    api.onGet('/payment-methods').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas')
    const ui = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Comandas' })).toBeInTheDocument()
    await ui.click(await screen.findByRole('button', { name: /Mesa 1/ }))
    const dialog = await screen.findByRole('dialog', { name: /Abrir mesa/ })
    await ui.click(dialog.querySelector('button[type="submit"]') as HTMLButtonElement)
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs')).toBe(true))
    expect(await screen.findByRole('heading', { name: /C-1/ })).toBeInTheDocument()
  })

  it('abre comanda avulsa com cliente cadastrado na hora', async () => {
    api.onPost('/customers/quick').reply(201, { id: 'cus-9', name: 'Ana Souza', phoneHint: '(**) *****-7777', active: true })
    api.onPost('/tabs').reply(201, { id: 'tab-2', type: 'STANDALONE', status: 'OPEN', number: 'C-2', covers: 2, subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [], createdAt: '2026-10-30T12:00:00Z', version: 0 })
    api.onGet('/tabs/tab-2').reply(200, { id: 'tab-2', type: 'STANDALONE', status: 'OPEN', number: 'C-2', covers: 2, customerId: 'cus-9', customerName: 'Ana Souza', subtotal: '0', discountAmount: '0', surchargeAmount: '0', total: '0', items: [], createdAt: '2026-10-30T12:00:00Z', version: 0 })
    api.onGet('/catalog/store-items').reply(200, { content: [], page: 0, size: 40, totalElements: 0, totalPages: 0 })
    api.onGet('/payment-methods').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Comanda avulsa' }))
    const dialog = await screen.findByRole('dialog')
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar cliente' }))
    await ui.type(within(dialog).getByLabelText('Nome'), 'Ana Souza')
    await ui.type(within(dialog).getByLabelText('Telefone'), '123')
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar e vincular' }))
    expect(await within(dialog).findByText('Informe o telefone com DDD.')).toBeInTheDocument()
    expect(api.history.post.some((req) => req.url === '/customers/quick')).toBe(false)
    await ui.clear(within(dialog).getByLabelText('Telefone'))
    await ui.type(within(dialog).getByLabelText('Telefone'), '(11) 98888-7777')
    await ui.type(within(dialog).getByLabelText('CPF (opcional)'), '390.533.447-05')
    await ui.click(within(dialog).getByRole('button', { name: 'Cadastrar e vincular' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/customers/quick')).toBe(true))
    expect(JSON.parse(api.history.post.find((req) => req.url === '/customers/quick')?.data as string))
      .toEqual({ name: 'Ana Souza', phone: '(11) 98888-7777', document: '390.533.447-05' })
    expect(await within(dialog).findByText(/Ana Souza/)).toBeInTheDocument()
    await ui.click(dialog.querySelector('button[type="submit"]') as HTMLButtonElement)
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs')).toBe(true))
    expect(JSON.parse(api.history.post.find((req) => req.url === '/tabs')?.data as string))
      .toEqual({ type: 'STANDALONE', covers: 2, customerId: 'cus-9' })
    expect(await screen.findByText('Ana Souza')).toBeInTheDocument()
  })

  it('configura a taxa de serviço da loja', async () => {
    api.onGet('/dining/service-fee').reply(200, { enabled: false, percent: '10.00' })
    api.onPut('/dining/service-fee').reply(200, { enabled: true, percent: '12.50' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Taxa de serviço' }))
    const dialog = await screen.findByRole('dialog', { name: 'Taxa de serviço da loja' })
    const percent = await within(dialog).findByLabelText('Percentual (%)')
    expect(percent).toHaveValue('10,00')
    expect(percent).toBeDisabled()
    await ui.click(within(dialog).getByRole('switch', { name: 'Cobrar taxa de serviço' }))
    await ui.clear(percent)
    await ui.type(percent, '35')
    expect(within(dialog).getByText('Informe de 0 a 30.')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Salvar' })).toBeDisabled()
    await ui.clear(percent)
    await ui.type(percent, '12,5')
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put[0]?.data as string)).toEqual({ enabled: true, percent: '12.5' })
  })

  it('mostra as comandas da mesa, abre outra nela e fecha a mesa com um pagamento', async () => {
    const tableTabs = (id: string, guestName: string, total: string) => ({
      id, type: 'TABLE', status: 'OPEN', number: id.toUpperCase(), tableId: 't-5', tableName: 'Mesa 5', guestName,
      covers: 1, subtotal: total, discountAmount: '0', surchargeAmount: '0', total, items: [],
      createdAt: '2026-10-30T12:00:00Z', version: 0,
    })
    api.onGet('/dining-tables').reply(200, [{
      id: 't-5', storeId: 's', name: 'Mesa 5', seats: 6, status: 'OCCUPIED', posX: 40, posY: 40, active: true,
      openTabId: 'c-1', openTabNumber: 'C-1', openTabCount: 2, openTotal: '58.80',
      openTabs: [
        { id: 'c-1', number: 'C-1', guestName: 'João', status: 'OPEN', total: '49.90' },
        { id: 'c-2', number: 'C-2', guestName: 'Maria', status: 'OPEN', total: '8.90' },
      ],
      version: 0,
    }])
    api.onGet('/dining-tables/t-5/tabs').reply(200, {
      tableId: 't-5', tableName: 'Mesa 5', status: 'OCCUPIED',
      tabs: [tableTabs('c-1', 'João', '49.90'), tableTabs('c-2', 'Maria', '8.90')],
      subtotal: '58.80', serviceFee: '0.00', total: '58.80',
    })
    api.onGet('/payment-methods').reply(200, [
      { id: 'pm-cash', name: 'Dinheiro', kind: 'CASH', opensDrawer: true, requiresConfirmation: false, active: true, sortOrder: 0, version: 0 },
    ])
    api.onPost('/dining-tables/t-5/close').reply(200, { tableId: 't-5', tabs: [], total: '58.80', changeAmount: '41.20' })
    renderRoutes(buildRoutes({ includeDev: false }), '/comandas')
    const ui = userEvent.setup()

    const card = await screen.findByRole('button', { name: /Mesa 5/ })
    expect(card).toHaveTextContent('2 comanda(s) · R$ 58,80')
    await ui.click(card)
    const dialog = await screen.findByRole('dialog', { name: 'Mesa 5' })
    const list = await within(dialog).findByRole('list', { name: 'Comandas da mesa' })
    expect(within(list).getByRole('link', { name: /João/ })).toHaveAttribute('href', '/comandas/c-1')
    expect(within(list).getByRole('link', { name: /Maria/ })).toBeInTheDocument()
    expect(dialog).toHaveTextContent('R$ 58,80')

    await ui.click(within(dialog).getByRole('button', { name: 'Fechar mesa' }))
    await ui.type(await within(dialog).findByLabelText('Dinheiro'), '100,00')
    await ui.click(within(dialog).getByRole('button', { name: 'Dinheiro' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/dining-tables/t-5/close')).toBe(true))
    const closeRequest = api.history.post.find((req) => req.url === '/dining-tables/t-5/close')
    expect(JSON.parse(closeRequest?.data as string)).toEqual({
      payments: [{ paymentMethodId: 'pm-cash', amount: '58.80', receivedAmount: '100.00' }],
    })
    expect(closeRequest?.headers?.['Idempotency-Key']).toBeTruthy()
    expect(await screen.findByText('Mesa fechada. Troco: R$ 41,20.')).toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: /Mesa 5/ }))
    const again = await screen.findByRole('dialog', { name: 'Mesa 5' })
    await ui.click(within(again).getByRole('button', { name: 'Nova comanda nesta mesa' }))
    const form = await screen.findByRole('dialog', { name: 'Nova comanda na Mesa 5' })
    await ui.type(within(form).getByLabelText('Nome do cliente'), 'Pedro')
    api.onPost('/tabs').reply(201, tableTabs('c-3', 'Pedro', '0'))
    await ui.click(within(form).getByRole('button', { name: 'Abrir mesa' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/tabs')).toBe(true))
    expect(JSON.parse(api.history.post.find((req) => req.url === '/tabs')?.data as string)).toMatchObject({
      type: 'TABLE', tableId: 't-5', guestName: 'Pedro', covers: 1,
    })
  })
})
