import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { platformAdminUser, signIn } from '@/test/session'

const SELF = 'pppppppp-pppp-4ppp-8ppp-pppppppppppp'

const ADMINS = [
  {
    id: SELF,
    fullName: 'Admin Plataforma',
    email: 'admin@plataforma.test',
    active: true,
    mustChangePassword: false,
    locked: false,
    createdAt: '2026-10-01T10:00:00Z',
  },
  {
    id: 'qqqqqqqq-qqqq-4qqq-8qqq-qqqqqqqqqqqq',
    fullName: 'Segunda Admin',
    email: 'segunda@plataforma.test',
    active: true,
    mustChangePassword: true,
    locked: false,
    createdAt: '2026-10-02T10:00:00Z',
  },
]

describe('administradores da plataforma', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api, platformAdminUser())
    api.onGet('/platform/admins').reply(200, ADMINS)
  })

  afterEach(() => api.restore())

  it('não oferece desativar a própria conta e confirma a desativação da outra', async () => {
    api.onPost('/platform/admins/qqqqqqqq-qqqq-4qqq-8qqq-qqqqqqqqqqqq/deactivate').reply(200, {
      ...ADMINS[1],
      active: false,
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/administradores')
    expect(await screen.findByText('Segunda Admin')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Desativar' })).toHaveLength(1)

    const ui = userEvent.setup()
    await ui.click(screen.getByRole('button', { name: 'Desativar' }))
    const dialog = await screen.findByRole('alertdialog')
    await ui.click(within(dialog).getByRole('button', { name: 'Desativar' }))

    expect(await screen.findByText('Administrador desativado. As sessões dele foram encerradas.')).toBeInTheDocument()
    expect(api.history.post?.some((item) => item.url?.endsWith('/deactivate'))).toBe(true)
  })

  it('cadastra um administrador com senha provisória', async () => {
    api.onPost('/platform/admins').reply(201, {
      id: 'rrrrrrrr-rrrr-4rrr-8rrr-rrrrrrrrrrrr',
      fullName: 'Terceira Admin',
      email: 'terceira@plataforma.test',
      active: true,
      mustChangePassword: true,
      locked: false,
      createdAt: '2026-11-03T10:00:00Z',
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/plataforma/administradores')
    const ui = userEvent.setup()
    await ui.click(await screen.findByRole('button', { name: 'Novo administrador' }))
    await ui.type(screen.getByLabelText('Nome completo'), 'Terceira Admin')
    await ui.type(screen.getByLabelText('E-mail'), 'terceira@plataforma.test')
    await ui.type(screen.getByLabelText('Senha provisória'), 'Plataforma2026x')
    await ui.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Administrador cadastrado. Informe a senha provisória a essa pessoa.')).toBeInTheDocument()
    const posted = api.history.post?.find((item) => item.url === '/platform/admins')
    expect(JSON.parse(posted?.data as string)).toMatchObject({
      fullName: 'Terceira Admin',
      email: 'terceira@plataforma.test',
      password: 'Plataforma2026x',
    })
  })
})
