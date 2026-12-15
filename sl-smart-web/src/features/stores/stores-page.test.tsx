import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn, STORE_A } from '@/test/session'
import type { Store } from './api/stores-api'

function store(overrides: Partial<Store> = {}): Store {
  return {
    id: STORE_A.id,
    name: STORE_A.name,
    slug: STORE_A.slug,
    type: 'ADEGA',
    document: '11222333000181',
    timezone: 'America/Sao_Paulo',
    active: true,
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-01T10:00:00Z',
    version: 2,
    ...overrides,
  }
}

describe('tela de lojas', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
  })

  afterEach(() => api.restore())

  it('lista lojas com tipo, CNPJ formatado e situação', async () => {
    api.onGet('/stores').reply(200, [store(), store({ id: 's-2', name: 'Loja Antiga', slug: 'antiga', active: false })])
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')

    const row = await screen.findByRole('row', { name: /Loja Centro/ })
    expect(within(row).getByText('Adega')).toBeInTheDocument()
    expect(within(row).getByText('11.222.333/0001-81')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /Loja Antiga/ })).getByText('Inativo')).toBeInTheDocument()
  })

  it('cadastra loja enviando somente campos preenchidos e mostra erro do servidor no campo', async () => {
    api.onGet('/stores').reply(200, [])
    api.onPost('/stores').replyOnce(409, {
      code: 'DUPLICATE_VALUE',
      detail: 'Já existe uma loja com este identificador.',
      details: [{ field: 'slug', message: 'Já existe uma loja com este identificador.' }],
    })
    api.onPost('/stores').reply(201, store())
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Nova loja' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova loja' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Loja Centro')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Tipo' }))
    await ui.click(await screen.findByRole('option', { name: 'Bar' }))
    await ui.type(within(sheet).getByLabelText('Identificador público'), 'centro')
    await ui.type(within(sheet).getByLabelText('CEP'), '01310-100')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    expect(await within(sheet).findByText('Já existe uma loja com este identificador.')).toBeInTheDocument()
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({
      name: 'Loja Centro',
      slug: 'centro',
      type: 'BAR',
      timezone: 'America/Sao_Paulo',
      address: { zipCode: '01310-100' },
    })

    await ui.clear(within(sheet).getByLabelText('Identificador público'))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Nova loja' })).not.toBeInTheDocument())
    expect(JSON.parse(api.history.post?.[1]?.data as string)).not.toHaveProperty('slug')
  })

  it('valida formato de cor e CEP no cliente', async () => {
    api.onGet('/stores').reply(200, [])
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Nova loja' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova loja' })
    await ui.type(within(sheet).getByLabelText('Cor principal'), 'azul')
    await ui.type(within(sheet).getByLabelText('CEP'), '123')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    expect(await within(sheet).findByText('Cor inválida (use #RRGGBB).')).toBeInTheDocument()
    expect(within(sheet).getByText('CEP inválido (8 dígitos).')).toBeInTheDocument()
    expect(api.history.post).toHaveLength(0)
  })

  it('edita com a versão atual e desativa após confirmação', async () => {
    api.onGet('/stores').reply(200, [store()])
    api.onPut(`/stores/${STORE_A.id}`).reply(200, store({ version: 3 }))
    api.onPost(`/stores/${STORE_A.id}/deactivate`).reply(422, {
      code: 'BUSINESS_RULE_VIOLATION',
      detail: 'A empresa deve manter ao menos uma loja ativa.',
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Loja Centro/ })
    await ui.click(within(row).getByRole('button', { name: 'Ações para Loja Centro' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Editar' }))
    const sheet = await screen.findByRole('dialog', { name: 'Editar loja' })
    await ui.clear(within(sheet).getByLabelText('Nome'))
    await ui.type(within(sheet).getByLabelText('Nome'), 'Loja Centro 2')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put?.[0]?.data as string)).toMatchObject({ name: 'Loja Centro 2', version: 2, slug: 'loja-centro' })

    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Editar loja' })).not.toBeInTheDocument())
    await ui.click(within(screen.getByRole('row', { name: /Loja Centro/ })).getByRole('button', { name: 'Ações para Loja Centro' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Desativar' }))
    const confirm = await screen.findByRole('alertdialog', { name: 'Desativar loja' })
    await ui.click(within(confirm).getByRole('button', { name: 'Desativar' }))

    expect(await screen.findByText('A empresa deve manter ao menos uma loja ativa.')).toBeInTheDocument()
    expect(screen.getByRole('alertdialog', { name: 'Desativar loja' })).toBeInTheDocument()
  })

  it('envia o logo da loja em edição', async () => {
    api.onGet('/stores').reply(200, [store()])
    api.onPost(`/stores/${STORE_A.id}/logo`).reply(200, store({ logoUrl: '/api/v1/public/media/x-lg.jpg', logoThumbnailUrl: '/api/v1/public/media/x-sm.jpg' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Loja Centro/ })
    await ui.click(within(row).getByRole('button', { name: 'Ações para Loja Centro' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Editar' }))
    const sheet = await screen.findByRole('dialog', { name: 'Editar loja' })
    const file = new File([new Uint8Array([1, 2, 3])], 'logo.png', { type: 'image/png' })
    await ui.upload(within(sheet).getByLabelText('Enviar logo'), file)

    await waitFor(() => expect(api.history.post?.some((req) => req.url === `/stores/${STORE_A.id}/logo`)).toBe(true))
  })

  it('envia o logo escolhido no cadastro depois que a loja existe', async () => {
    api.onGet('/stores').reply(200, [])
    api.onPost('/stores').reply(201, store({ id: 'new-store' }))
    api.onPost('/stores/new-store/logo').reply(200, store({ id: 'new-store', logoUrl: '/api/v1/public/media/y-lg.jpg' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/lojas')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Nova loja' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova loja' })
    const file = new File([new Uint8Array([1, 2, 3])], 'logo.webp', { type: 'image/webp' })
    await ui.upload(within(sheet).getByLabelText('Enviar logo'), file)
    await ui.type(within(sheet).getByLabelText('Nome'), 'Loja Nova')
    await ui.click(within(sheet).getByRole('combobox', { name: 'Tipo' }))
    await ui.click(await screen.findByRole('option', { name: 'Bar' }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post?.some((req) => req.url === '/stores/new-store/logo')).toBe(true))
    const createIndex = api.history.post?.findIndex((req) => req.url === '/stores') ?? -1
    const logoIndex = api.history.post?.findIndex((req) => req.url === '/stores/new-store/logo') ?? -1
    expect(createIndex).toBeGreaterThanOrEqual(0)
    expect(logoIndex).toBeGreaterThan(createIndex)
  })
})
