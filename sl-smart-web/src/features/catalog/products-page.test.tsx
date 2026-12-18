import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { cashierUser, signIn } from '@/test/session'
import type { Category, Product, ProductSummary } from './api/catalog-api'

const CATEGORY: Category = {
  id: 'cat-1',
  name: 'Destilados',
  sortOrder: 0,
  active: true,
  productCount: 1,
  createdAt: '2026-10-01T10:00:00Z',
  updatedAt: '2026-10-01T10:00:00Z',
  version: 1,
}

function summary(overrides: Partial<ProductSummary> = {}): ProductSummary {
  return {
    id: 'p-1',
    name: 'Gin tônica',
    categoryId: CATEGORY.id,
    categoryName: CATEGORY.name,
    type: 'STANDARD',
    unit: 'UN',
    sellable: true,
    active: true,
    variantCount: 1,
    minPrice: '18.00',
    maxPrice: '18.00',
    codes: ['GIN-1'],
    tags: [],
    version: 1,
    ...overrides,
  }
}

function product(): Product {
  return {
    id: 'p-1',
    categoryId: CATEGORY.id,
    categoryName: CATEGORY.name,
    name: 'Gin tônica',
    type: 'STANDARD',
    unit: 'UN',
    sellable: true,
    trackStock: false,
    ageRestricted: false,
    sendToKitchen: false,
    tags: [],
    active: true,
    variants: [
      {
        id: 'v-1',
        salePrice: '18.00',
        active: true,
        barcodes: [],
        recipe: [],
      },
    ],
    comboItems: [],
    addonGroups: [],
    images: [],
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-01T10:00:00Z',
    version: 1,
  }
}

function page(content: ProductSummary[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

describe('tela de produtos', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/catalog/categories').reply(200, [CATEGORY])
    api.onGet('/catalog/addon-groups').reply(200, [])
    api.onGet('/audit-logs').reply(200, { content: [], page: 0, size: 8, totalElements: 0, totalPages: 0 })
  })

  afterEach(() => api.restore())

  it('lista produtos com preço e cadastra um produto simples', async () => {
    api.onGet('/catalog/products').reply(200, page([summary()]))
    api.onPost('/catalog/products').reply(201, product())
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Gin tônica/ })
    expect(within(row).getByText('R$ 18,00')).toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: 'Novo produto' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo produto' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Caipirinha')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Categoria' }))
    await ui.click(await screen.findByRole('option', { name: 'Destilados' }))
    await ui.type(within(sheet).getByLabelText('Preço'), '22.00')
    expect(within(sheet).getByLabelText('Enviar imagem')).toBeInTheDocument()
    expect(within(sheet).getByText('As fotos sobem junto com o produto, ao salvar.')).toBeInTheDocument()
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByLabelText('Enviar imagem')).toBeInTheDocument()
    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/catalog/products')).toBe(true))
    const body = JSON.parse(api.history.post?.find((req) => req.url === '/catalog/products')?.data as string)
    expect(body).toMatchObject({
      name: 'Caipirinha',
      categoryId: CATEGORY.id,
      type: 'STANDARD',
      unit: 'UN',
      variants: [{ salePrice: '22.00', active: true }],
    })
  })

  it('envia à cozinha com estação própria do KDS', async () => {
    api.onGet('/catalog/products').reply(200, page([]))
    api.onPost('/catalog/products').reply(201, product())
    api.onGet('/kitchen/stations').reply(200, [
      { id: 'st-1', name: 'Cozinha', code: 'KITCHEN', alertAfterMinutes: 15, sortOrder: 0, active: true, version: 0 },
      { id: 'st-2', name: 'Bar', code: 'BAR', alertAfterMinutes: 8, sortOrder: 3, active: true, version: 0 },
    ])
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Novo produto' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo produto' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Caipirinha')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Categoria' }))
    await ui.click(await screen.findByRole('option', { name: 'Destilados' }))
    await ui.type(within(sheet).getByLabelText('Preço'), '22.00')
    expect(within(sheet).queryByRole('combobox', { name: 'Estação do KDS' })).not.toBeInTheDocument()
    await ui.click(within(sheet).getByLabelText('Enviar à cozinha'))
    const station = within(sheet).getByRole('combobox', { name: 'Estação do KDS' })
    expect(station).toHaveTextContent('Usar a estação da categoria')
    await ui.click(station)
    await ui.click(await screen.findByRole('option', { name: 'Bar' }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/catalog/products')).toBe(true))
    const body = JSON.parse(api.history.post?.find((req) => req.url === '/catalog/products')?.data as string)
    expect(body).toMatchObject({ sendToKitchen: true, kitchenStationCode: 'BAR', serviceFeeExempt: false })
  })

  it('grava a quantidade em estoque no cadastro do produto', async () => {
    api.onGet('/catalog/products').reply(200, page([]))
    api.onPost('/catalog/products').reply(201, product())
    api.onGet('/stock/balances').reply(200, {
      content: [
        {
          variantId: 'v-1',
          productId: 'p-1',
          productName: 'Gin tônica',
          displayName: 'Gin tônica',
          unit: 'UN',
          quantity: 0,
          reservedQuantity: 0,
          available: 0,
          avgCost: 0,
          lowStock: false,
          lots: [],
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    })
    api.onPost('/stock/movements').reply(201, { id: 'm-1' })
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo produto' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo produto' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Caipirinha')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Categoria' }))
    await ui.click(await screen.findByRole('option', { name: 'Destilados' }))
    await ui.type(within(sheet).getByLabelText('Preço'), '22.00')
    await ui.type(within(sheet).getByLabelText('Custo'), '5.5')
    await ui.type(within(sheet).getByLabelText('Quantidade em estoque'), '12')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/stock/movements')).toBe(true))
    const productBody = JSON.parse(api.history.post?.find((req) => req.url === '/catalog/products')?.data as string)
    const movement = JSON.parse(api.history.post?.find((req) => req.url === '/stock/movements')?.data as string)
    expect(productBody.trackStock).toBe(true)
    expect(movement).toMatchObject({
      variantId: 'v-1',
      reason: 'ADJUSTMENT_IN',
      quantity: '12',
      unitCost: '5.50',
      notes: 'Quantidade informada no cadastro do produto',
    })
  })

  it('envia a foto escolhida no cadastro depois que o produto existe', async () => {
    api.onGet('/catalog/products').reply(200, page([]))
    api.onPost('/catalog/products').reply(201, product())
    api.onPost('/catalog/products/p-1/images').reply(201, [
      { id: 'img-1', url: '/foto.webp', thumbnailUrl: '/foto-thumb.webp', width: 10, height: 10 },
    ])
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo produto' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo produto' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Caipirinha')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Categoria' }))
    await ui.click(await screen.findByRole('option', { name: 'Destilados' }))
    await ui.type(within(sheet).getByLabelText('Preço'), '22.00')
    const file = new File(['img'], 'foto.webp', { type: 'image/webp' })
    await ui.upload(within(sheet).getByLabelText('Enviar imagem'), file)
    expect(within(sheet).getByText('Principal')).toBeInTheDocument()
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/catalog/products/p-1/images')).toBe(true))
    const productIndex = api.history.post?.findIndex((req) => req.url === '/catalog/products') ?? -1
    const imageIndex = api.history.post?.findIndex((req) => req.url === '/catalog/products/p-1/images') ?? -1
    expect(productIndex).toBeGreaterThanOrEqual(0)
    expect(imageIndex).toBeGreaterThan(productIndex)
  })

  it('cadastra a categoria que falta e já deixa selecionada no produto', async () => {
    api.onGet('/catalog/products').reply(200, page([]))
    api.onPost('/catalog/categories').reply(201, {
      id: 'cat-new',
      name: 'Porções',
      sortOrder: 0,
      active: true,
      productCount: 0,
      createdAt: '2026-10-01T10:00:00Z',
      updatedAt: '2026-10-01T10:00:00Z',
      version: 0,
    })
    api.onPost('/catalog/products').reply(201, product())
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo produto' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo produto' })
    await ui.click(within(sheet).getByRole('button', { name: 'Nova categoria' }))
    await ui.type(within(sheet).getByLabelText('Nome da categoria'), 'Porções')
    await ui.click(within(sheet).getByRole('button', { name: 'Cadastrar categoria' }))

    expect(await within(sheet).findByRole('combobox', { name: 'Categoria' })).toHaveTextContent('Porções')
    await ui.type(within(sheet).getByLabelText('Nome'), 'Batata frita')
    await ui.type(within(sheet).getByLabelText('Preço'), '18.00')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/catalog/products')).toBe(true))
    const categoryBody = JSON.parse(api.history.post?.find((req) => req.url === '/catalog/categories')?.data as string)
    const productBody = JSON.parse(api.history.post?.find((req) => req.url === '/catalog/products')?.data as string)
    expect(categoryBody).toMatchObject({ name: 'Porções', sortOrder: 0 })
    expect(productBody.categoryId).toBe('cat-new')
  })

  it('importa planilha e recusa quando a API devolve erros de linha', async () => {
    api.onGet('/catalog/products').reply(200, page([]))
    api.onPost('/catalog/import').replyOnce(400, {
      code: 'VALIDATION_ERROR',
      detail: 'Um ou mais campos estão inválidos.',
      details: [{ field: 'linha 2', message: 'Preço inválido.' }],
    })
    api.onPost('/catalog/import').reply(200, { createdProducts: 1, updatedProducts: 0, variantRows: 1 })
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Importar planilha' }))
    const dialog = await screen.findByRole('dialog', { name: 'Importar e exportar catálogo' })
    const file = new File(['categoria,nome,preco\nDestilados,Gin,abc'], 'catalogo.csv', { type: 'text/csv' })
    await ui.upload(within(dialog).getByLabelText('Arquivo CSV ou XLSX'), file)
    await ui.click(within(dialog).getByRole('button', { name: 'Importar' }))

    expect(await within(dialog).findByText('Nada foi gravado. Corrija as linhas abaixo:')).toBeInTheDocument()
    expect(within(dialog).getByText('linha 2: Preço inválido.')).toBeInTheDocument()

    await ui.click(within(dialog).getByRole('button', { name: 'Importar' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Importar e exportar catálogo' })).not.toBeInTheDocument())
  })

  it('exclui o produto depois da confirmação', async () => {
    api.onGet('/catalog/products').reply(200, page([summary()]))
    api.onDelete('/catalog/products/p-1').reply(204)
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Ações para Gin tônica' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Excluir' }))
    const confirm = await screen.findByRole('alertdialog', { name: 'Excluir produto' })
    await ui.click(within(confirm).getByRole('button', { name: 'Excluir' }))

    await waitFor(() => expect(api.history.delete?.some((req) => req.url === '/catalog/products/p-1')).toBe(true))
    expect(await screen.findByText('Produto excluído.')).toBeInTheDocument()
  })

  it('caixa com CATALOG_VIEW consulta a lista e não vê ações de gestão', async () => {
    api.restore()
    api = new MockAdapter(apiClient)
    signIn(api, cashierUser())
    api.onGet('/catalog/categories').reply(200, [CATEGORY])
    api.onGet('/catalog/products').reply(200, page([summary()]))
    renderRoutes(buildRoutes({ includeDev: false }), '/catalogo/produtos')

    expect(await screen.findByRole('row', { name: /Gin tônica/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Novo produto' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Importar planilha' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Exportar' })).not.toBeInTheDocument()
  })
})
