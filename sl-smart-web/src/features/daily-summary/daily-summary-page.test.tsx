import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { signIn } from '@/test/session'

const recipient = {
  id: 'r-1', name: 'Dono', phone: '5511912345678', models: ['FINANCIAL', 'STOCK'], active: true,
  consentAt: '2026-12-01T10:00:00Z', version: 0,
}

describe('resumo do dia no WhatsApp', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/daily-summary/recipients').reply(200, [recipient])
    api.onGet('/daily-summary/preview').reply(200, {
      date: '2026-12-16', from: '2026-12-16T21:00:00Z', to: '2026-12-17T05:00:00Z',
      messages: [
        { model: 'FINANCIAL', title: 'Resumo financeiro', text: '*Resumo financeiro* — Bar, 16/12/2026\nFaturamento: R$ 20,00' },
        { model: 'STOCK', title: 'Resumo de estoque', text: 'Abaixo do mínimo: 1' },
        { model: 'OPERATIONS', title: 'Resumo da operação', text: 'Mais vendidos: Chopp R$ 20,00' },
      ],
    })
    api.onGet('/daily-summary/dispatches').reply(200, [
      { id: 'd-1', date: '2026-12-15', model: 'FINANCIAL', destination: '5511912345678', trigger: 'AUTO', createdAt: '2026-12-16T05:00:00Z' },
    ])
  })

  afterEach(() => api.restore())

  it('mostra destinatários, prévia e últimos envios', async () => {
    renderRoutes(buildRoutes({ includeDev: false }), '/resumo-do-dia')
    expect(await screen.findByRole('heading', { name: 'Resumo do dia no WhatsApp' })).toBeInTheDocument()
    expect((await screen.findAllByText('Dono')).length).toBeGreaterThan(0)
    expect(screen.getAllByText('+55 (11) 91234-5678').length).toBeGreaterThan(0)
    expect(await screen.findByRole('article', { name: 'Resumo financeiro' })).toHaveTextContent('Faturamento: R$ 20,00')
    expect(screen.getByText(/Financeiro · \+55 \(11\) 91234-5678 · automático/)).toBeInTheDocument()
  })

  it('exige autorização ao cadastrar e envia os modelos marcados', async () => {
    api.onPost('/daily-summary/recipients').reply(201, { ...recipient, id: 'r-2' })
    renderRoutes(buildRoutes({ includeDev: false }), '/resumo-do-dia')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Novo destinatário' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo destinatário' })
    await ui.type(within(sheet).getByLabelText('Nome'), 'Gerente')
    await ui.type(within(sheet).getByLabelText('WhatsApp'), '11988887777')
    await ui.click(within(sheet).getByRole('checkbox', { name: /Operação/ }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    expect(await within(sheet).findByText('Confirme a autorização do destinatário.')).toBeInTheDocument()
    expect(api.history.post).toHaveLength(0)

    await ui.click(within(sheet).getByRole('checkbox', { name: /autorizou/ }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({
      name: 'Gerente', phone: '11988887777', models: ['FINANCIAL', 'OPERATIONS'], active: true, consent: true,
    })
  })

  it('envia agora depois de confirmar', async () => {
    api.onPost('/daily-summary/send').reply(200, { date: '2026-12-16', messages: 2, recipients: ['Dono'] })
    renderRoutes(buildRoutes({ includeDev: false }), '/resumo-do-dia')
    const ui = userEvent.setup()
    await screen.findAllByText('Dono')
    await ui.click(screen.getByRole('button', { name: 'Enviar agora' }))
    const confirm = await screen.findByRole('alertdialog')
    await ui.click(within(confirm).getByRole('button', { name: 'Enviar agora' }))
    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(api.history.post?.[0]?.url).toBe('/daily-summary/send')
  })
})
