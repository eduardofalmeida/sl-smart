import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

describe('reposição', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/insights/replenishment').reply(200, [
      {
        variantId: 'v-1', productName: 'Pilsen', variantName: '600ml', quantity: '1.000', minStock: '4.000', suggested: '7.000',
        supplierId: 's-1', supplierName: 'Ambev', supplierCode: 'AMB-1', purchaseUnit: 'CX', purchaseFactor: '12', lastCost: '4.50',
      },
      { variantId: 'v-2', productName: 'Vinho', quantity: '0', minStock: '2.000', suggested: '4.000' },
    ])
  })

  afterEach(() => api.restore())

  it('lista itens abaixo do mínimo com o fornecedor preferido', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/reposicao')
    expect(await screen.findByRole('heading', { name: 'Sugestão de reposição' })).toBeInTheDocument()
    expect(await screen.findByText(/Pilsen/)).toBeInTheDocument()
    expect(screen.getByText('7')).toBeInTheDocument()
    expect(screen.getByText(/Ambev · AMB-1 · caixa com 12/)).toBeInTheDocument()
    expect(screen.getByText('Sem fornecedor preferido')).toBeInTheDocument()
  })

  it('gera rascunhos por fornecedor e mostra o que ficou de fora', async () => {
    api.onPost('/purchase-orders/replenishment').reply(201, {
      orders: [{ id: 'po-1', number: 'PC-1', supplierName: 'Ambev', status: 'DRAFT', items: [] }],
      skipped: [{ variantId: 'v-2', displayName: 'Vinho', reason: 'Sem fornecedor preferido.' }],
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/reposicao')
    const ui = userEvent.setup()
    await screen.findByText(/Pilsen/)
    await ui.click(screen.getByRole('button', { name: 'Gerar pedidos de compra' }))
    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect((await screen.findAllByText(/1 pedido\(s\) em rascunho/)).length).toBeGreaterThan(0)
    expect(screen.getByText('Vinho: Sem fornecedor preferido.')).toBeInTheDocument()
    expect(screen.getByText(/PC-1 \(Ambev\)/)).toBeInTheDocument()
  })

  it('vincula fornecedor preferido com embalagem', async () => {
    api.onGet('/stock/variants/v-2/suppliers').reply(200, [])
    api.onGet('/suppliers').reply(200, {
      content: [{ id: 's-1', name: 'Ambev', active: true }, { id: 's-2', name: 'Vinícola', active: true }],
      page: 0, size: 100, totalElements: 2, totalPages: 1,
    })
    api.onPut('/stock/variants/v-2/suppliers').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/estoque/reposicao')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Fornecedores de Vinho' }))
    const dialog = await screen.findByRole('dialog', { name: 'Fornecedores de Vinho' })
    await ui.click(within(dialog).getByRole('button', { name: 'Adicionar fornecedor' }))
    await waitFor(() => expect(within(dialog).getByRole('option', { name: 'Vinícola' })).toBeInTheDocument())
    await ui.selectOptions(within(dialog).getByLabelText('Fornecedor'), 's-2')
    await ui.selectOptions(within(dialog).getByLabelText('Embalagem de compra'), 'CX')
    await ui.type(within(dialog).getByLabelText('Unidades por caixa'), '6')
    await ui.type(within(dialog).getByLabelText('Código no fornecedor'), 'VN-9')
    await ui.click(within(dialog).getByRole('radio', { name: 'Preferido' }))
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put?.[0]?.data as string)).toEqual({
      suppliers: [{ supplierId: 's-2', preferred: true, supplierCode: 'VN-9', purchaseUnit: 'CX', purchaseFactor: '6' }],
    })
  })
})
