import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { apiClient } from '@/lib/api/client'
import { renderWithProviders } from '@/test/render'
import { signIn } from '@/test/session'
import { CourierPanel, ZonePanel } from './components/delivery-records'

const courier = {
  id: 'c-1',
  name: 'Ana',
  phone: '11988887777',
  active: true,
  version: 2,
}

describe('cadastros do delivery', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
  })

  afterEach(() => api.restore())

  it('edita telefone do entregador e exclui quando a API aceita', async () => {
    api.onGet('/delivery/couriers').reply(200, [courier])
    api.onPut('/delivery/couriers/c-1').reply(200, { ...courier, name: 'Ana Souza', version: 3 })
    api.onDelete('/delivery/couriers/c-1').reply(204)
    renderWithProviders(<CourierPanel />)
    const ui = userEvent.setup()

    expect(await screen.findByText('(11) 98888-7777')).toBeInTheDocument()
    await ui.click(screen.getByRole('button', { name: 'Editar Ana' }))
    const dialog = await screen.findByRole('dialog', { name: 'Editar entregador' })
    const name = within(dialog).getByLabelText('Nome')
    await ui.clear(name)
    await ui.type(name, 'Ana Souza')
    await ui.click(within(dialog).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put.some((req) => req.url === '/delivery/couriers/c-1')).toBe(true))
    const body = JSON.parse(api.history.put.find((req) => req.url === '/delivery/couriers/c-1')?.data as string)
    expect(body).toMatchObject({ name: 'Ana Souza', phone: '11988887777', active: true, version: 2 })

    await ui.click(await screen.findByRole('button', { name: 'Excluir Ana' }))
    const confirm = await screen.findByRole('alertdialog')
    await ui.click(within(confirm).getByRole('button', { name: 'Excluir' }))
    await waitFor(() => expect(api.history.delete.some((req) => req.url === '/delivery/couriers/c-1')).toBe(true))
  })

  it('abre a zona com taxa, prazo e pedido mínimo', async () => {
    api.onGet('/delivery/zones').reply(200, [])
    renderWithProviders(<ZonePanel />)
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Adicionar' }))
    const dialog = await screen.findByRole('dialog', { name: 'Nova zona' })
    expect(within(dialog).getByLabelText('Taxa de entrega')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Tempo estimado (min)')).toHaveValue('40')
    expect(within(dialog).getByLabelText('Pedido mínimo')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Prefixos de CEP')).toBeInTheDocument()
  })
})
