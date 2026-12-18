import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { cashierUser, signIn } from '@/test/session'

const STATIONS = [
  { id: 'st-0', storeId: 's', name: 'Churrasqueira', code: 'GRILL', alertAfterMinutes: 20, sortOrder: 0, active: false, version: 0 },
  { id: 'st-1', storeId: 's', name: 'Cozinha', code: 'KITCHEN', alertAfterMinutes: 15, sortOrder: 1, active: true, version: 2 },
  { id: 'st-2', storeId: 's', name: 'Bar', code: 'BAR', alertAfterMinutes: 8, sortOrder: 3, active: true, version: 0 },
]

describe('estações da cozinha', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    api.onGet('/kitchen/stations').reply(200, STATIONS)
  })

  afterEach(() => api.restore())

  it('marca a padrão, cria estação com código em maiúsculas e renomeia', async () => {
    signIn(api)
    api.onPost('/kitchen/stations').reply(201, { ...STATIONS[2], id: 'st-9', name: 'Sobremesas', code: 'DESSERT' })
    api.onPut('/kitchen/stations/st-1').reply(200, { ...STATIONS[1], name: 'Cozinha quente' })
    renderRoutes(buildRoutes({ includeDev: false }), '/cozinha/estacoes')
    const ui = userEvent.setup()

    const kitchen = await screen.findByRole('row', { name: /Cozinha/ })
    expect(within(kitchen).getByText('Padrão')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /Churrasqueira/ })).queryByText('Padrão')).not.toBeInTheDocument()

    await ui.click(screen.getByRole('button', { name: 'Nova estação' }))
    const sheet = await screen.findByRole('dialog', { name: 'Nova estação' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Sobremesas')
    await ui.type(within(sheet).getByLabelText('Código'), 'dessert')
    await ui.clear(within(sheet).getByLabelText('Tempo-alvo'))
    await ui.type(within(sheet).getByLabelText('Tempo-alvo'), '500')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    expect(await within(sheet).findByText('Informe de 1 a 180 minutos.')).toBeInTheDocument()
    await ui.clear(within(sheet).getByLabelText('Tempo-alvo'))
    await ui.type(within(sheet).getByLabelText('Tempo-alvo'), '10')
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post[0]?.data as string))
      .toEqual({ name: 'Sobremesas', code: 'DESSERT', alertAfterMinutes: 10, sortOrder: 4 })

    await ui.click(within(screen.getByRole('row', { name: /Cozinha/ })).getByRole('button', { name: 'Ações para Cozinha' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Editar' }))
    const edit = await screen.findByRole('dialog', { name: 'Editar estação' })
    expect(within(edit).getByLabelText('Código')).toHaveAttribute('readonly')
    await ui.clear(within(edit).getByLabelText('Nome'))
    await ui.type(within(edit).getByLabelText('Nome'), 'Cozinha quente')
    await ui.click(within(edit).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.put).toHaveLength(1))
    expect(JSON.parse(api.history.put[0]?.data as string))
      .toEqual({ name: 'Cozinha quente', code: 'KITCHEN', alertAfterMinutes: 15, sortOrder: 1, version: 2 })
  })

  it('desativa estação depois de confirmar', async () => {
    signIn(api)
    api.onPost('/kitchen/stations/st-2/deactivate').reply(200, { ...STATIONS[2], active: false })
    renderRoutes(buildRoutes({ includeDev: false }), '/cozinha/estacoes')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Ações para Bar' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Desativar' }))
    const confirm = await screen.findByRole('alertdialog', { name: 'Desativar estação' })
    expect(confirm).toHaveTextContent('estação da categoria ou para a padrão')
    await ui.click(within(confirm).getByRole('button', { name: 'Desativar' }))
    await waitFor(() => expect(api.history.post.some((req) => req.url === '/kitchen/stations/st-2/deactivate')).toBe(true))
  })

  it('não abre a gestão para quem não configura a loja', async () => {
    signIn(api, cashierUser())
    renderRoutes(buildRoutes({ includeDev: false }), '/cozinha/estacoes')
    expect(await screen.findByRole('heading', { name: 'Acesso não permitido' })).toBeInTheDocument()
    expect(api.history.get.some((req) => req.url === '/kitchen/stations')).toBe(false)
  })
})
