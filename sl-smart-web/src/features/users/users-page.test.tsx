import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MockAdapter from 'axios-mock-adapter'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { buildRoutes } from '@/app/router'
import { apiClient } from '@/lib/api/client'
import { renderRoutes } from '@/test/render'
import { ALL_PERMISSIONS, ownerUser, signIn, STORE_A, STORE_B } from '@/test/session'
import type { User } from './api/users-api'

const ROLES = [
  { code: 'OWNER', name: 'Proprietário', description: 'Acesso total.', permissions: ALL_PERMISSIONS },
  { code: 'MANAGER', name: 'Gerente', description: 'Gestão das lojas.', permissions: ['PDV_ACCESS', 'USERS_MANAGE'] },
  { code: 'CASHIER', name: 'Caixa', description: 'Operação de PDV.', permissions: ['PDV_ACCESS', 'CASHIER_OPEN'] },
]
const PERMISSIONS = [
  { code: 'PDV_ACCESS', module: 'PDV', name: 'Acessar PDV', description: 'Vendas no PDV.' },
  { code: 'PDV_DISCOUNT', module: 'PDV', name: 'Conceder desconto', description: 'Descontos.' },
  { code: 'CASHIER_OPEN', module: 'CAIXA', name: 'Abrir e fechar caixa', description: 'Turnos.' },
  { code: 'USERS_MANAGE', module: 'ADMIN', name: 'Gerenciar usuários', description: 'Usuários.' },
]
const INACTIVE_STORE_ID = '33333333-3333-4333-8333-333333333333'

function user(overrides: Partial<User> = {}): User {
  return {
    id: 'u-1',
    email: 'caio@adega.test',
    fullName: 'Caio Caixa',
    status: 'ACTIVE',
    roles: ['CASHIER'],
    storeIds: [STORE_A.id],
    permissionOverrides: {},
    effectivePermissions: ['PDV_ACCESS', 'CASHIER_OPEN'],
    mustChangePassword: false,
    locked: false,
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-01T10:00:00Z',
    version: 3,
    ...overrides,
  }
}

function page(content: User[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

describe('tela de usuários', () => {
  let api: MockAdapter

  beforeEach(() => {
    api = new MockAdapter(apiClient)
    signIn(api)
    api.onGet('/access/roles').reply(200, ROLES)
    api.onGet('/access/permissions').reply(200, PERMISSIONS)
  })

  afterEach(() => api.restore())

  it('lista usuários com papéis, situação e filtros enviados à API', async () => {
    api.onGet('/users').reply(200, page([user({ locked: true, mustChangePassword: true })]))
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    const table = await screen.findByRole('table')
    const row = await within(table).findByRole('row', { name: /Caio Caixa/ })
    expect(within(row).getByText('Caixa')).toBeInTheDocument()
    expect(within(row).getByText('Bloqueado')).toBeInTheDocument()
    expect(within(row).getByText('Troca de senha pendente')).toBeInTheDocument()

    await ui.click(screen.getByRole('combobox', { name: 'Situação' }))
    await ui.click(await screen.findByRole('option', { name: 'Inativo' }))
    await ui.type(screen.getByRole('searchbox', { name: 'Buscar por nome ou e-mail' }), 'caio')

    await waitFor(() => {
      const last = api.history.get?.filter((r) => r.url === '/users').at(-1)
      expect(last?.params).toMatchObject({ status: 'INACTIVE', search: 'caio', page: 0, size: 20 })
    })
  })

  it('cadastra usuário com lojas e ajustes de permissão, enviando apenas o necessário', async () => {
    api.onGet('/users').reply(200, page([]))
    api.onPost('/users').reply(201, user())
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo usuário' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo usuário' })
    await ui.type(within(sheet).getByLabelText('Nome completo'), 'Caio Caixa')
    await ui.type(within(sheet).getByLabelText('E-mail'), 'caio@adega.test')
    await ui.type(within(sheet).getByLabelText('Senha provisória'), 'Provisoria2026x')
    await ui.click(within(sheet).getByRole('checkbox', { name: 'Caixa' }))
    await ui.click(within(sheet).getByRole('checkbox', { name: STORE_B.name }))

    const discount = within(sheet).getByRole('combobox', { name: 'Conceder desconto' })
    await ui.click(discount)
    await ui.click(await screen.findByRole('option', { name: 'Conceder' }))

    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({
      fullName: 'Caio Caixa',
      email: 'caio@adega.test',
      password: 'Provisoria2026x',
      roles: ['CASHIER'],
      storeIds: [STORE_B.id],
      permissionOverrides: { PDV_DISCOUNT: 'GRANT' },
    })
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Novo usuário' })).not.toBeInTheDocument())
  })

  it('exige papel e loja (exceto para proprietário) antes de enviar', async () => {
    api.onGet('/users').reply(200, page([]))
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo usuário' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo usuário' })
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    expect(await within(sheet).findByText('Selecione ao menos um papel.')).toBeInTheDocument()
    expect(within(sheet).getByText('Selecione ao menos uma loja.')).toBeInTheDocument()
    expect(within(sheet).getByText('A senha deve ter entre 10 e 128 caracteres.')).toBeInTheDocument()

    await ui.click(within(sheet).getByRole('checkbox', { name: 'Proprietário' }))
    expect(within(sheet).getByText('Proprietários têm acesso a todas as lojas da empresa.')).toBeInTheDocument()
    expect(within(sheet).queryByRole('checkbox', { name: STORE_A.name })).not.toBeInTheDocument()
    expect(api.history.post).toHaveLength(0)
  })

  it('mostra no campo o erro de e-mail duplicado devolvido pela API', async () => {
    api.onGet('/users').reply(200, page([]))
    api.onPost('/users').reply(409, {
      code: 'DUPLICATE_VALUE',
      detail: 'Já existe um usuário com este e-mail.',
      details: [{ field: 'email', message: 'Já existe um usuário com este e-mail.' }],
    })
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo usuário' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo usuário' })
    await ui.type(within(sheet).getByLabelText('Nome completo'), 'Caio')
    await ui.type(within(sheet).getByLabelText('E-mail'), 'caio@adega.test')
    await ui.type(within(sheet).getByLabelText('Senha provisória'), 'Provisoria2026x')
    await ui.click(within(sheet).getByRole('checkbox', { name: 'Caixa' }))
    await ui.click(within(sheet).getByRole('checkbox', { name: STORE_A.name }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    expect(await within(sheet).findByText('Já existe um usuário com este e-mail.')).toBeInTheDocument()
    expect(within(sheet).getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true')
  })

  it('edita preservando a versão e lojas que não aparecem para quem edita', async () => {
    api.onGet('/users').reply(200, page([user({ storeIds: [STORE_A.id, INACTIVE_STORE_ID] })]))
    api.onPut('/users/u-1').reply(200, user())
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Caio Caixa/ })
    await ui.click(within(row).getByRole('button', { name: 'Ações para Caio Caixa' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Editar' }))
    const sheet = await screen.findByRole('dialog', { name: 'Editar usuário' })
    expect(within(sheet).getByLabelText('E-mail')).toBeDisabled()
    expect(within(sheet).queryByLabelText('Senha provisória')).not.toBeInTheDocument()

    await ui.click(within(sheet).getByRole('checkbox', { name: STORE_B.name }))
    await ui.click(within(sheet).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(api.history.put).toHaveLength(1))
    const body = JSON.parse(api.history.put?.[0]?.data as string)
    expect(body.version).toBe(3)
    expect(body.storeIds).toEqual([STORE_A.id, STORE_B.id, INACTIVE_STORE_ID])
    expect(body).not.toHaveProperty('email')
  })

  it('não oferece papéis acima das permissões de quem cadastra', async () => {
    signIn(api, ownerUser({ roles: ['MANAGER'], permissions: ['PDV_ACCESS', 'USERS_MANAGE'] }))
    api.onGet('/users').reply(200, page([]))
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    await ui.click(await screen.findByRole('button', { name: 'Novo usuário' }))
    const sheet = await screen.findByRole('dialog', { name: 'Novo usuário' })

    expect(within(sheet).getByRole('checkbox', { name: 'Proprietário' })).toBeDisabled()
    expect(within(sheet).getByRole('checkbox', { name: 'Caixa' })).toBeDisabled()
    expect(within(sheet).getByRole('checkbox', { name: 'Gerente' })).toBeEnabled()
  })

  it('desativa outro usuário após confirmação e não oferece desativar a si mesmo', async () => {
    api.onGet('/users').reply(200, page([user(), user({ id: ownerUser().id, fullName: 'Ana Proprietária', roles: ['OWNER'] })]))
    api.onPost('/users/u-1/deactivate').reply(200, user({ status: 'INACTIVE' }))
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    const selfRow = await screen.findByRole('row', { name: /Ana Proprietária/ })
    await ui.click(within(selfRow).getByRole('button', { name: 'Ações para Ana Proprietária' }))
    expect(screen.queryByRole('menuitem', { name: 'Desativar' })).not.toBeInTheDocument()
    await ui.keyboard('{Escape}')

    const row = screen.getByRole('row', { name: /Caio Caixa/ })
    await ui.click(within(row).getByRole('button', { name: 'Ações para Caio Caixa' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Desativar' }))
    const confirm = await screen.findByRole('alertdialog', { name: 'Desativar usuário' })
    await ui.click(within(confirm).getByRole('button', { name: 'Desativar' }))

    await waitFor(() => expect(api.history.post?.some((r) => r.url === '/users/u-1/deactivate')).toBe(true))
  })

  it('redefine a senha com senha provisória válida', async () => {
    api.onGet('/users').reply(200, page([user()]))
    api.onPost('/users/u-1/reset-password').reply(200, user({ mustChangePassword: true }))
    renderRoutes(buildRoutes({ includeDev: false }), '/usuarios')
    const ui = userEvent.setup()

    const row = await screen.findByRole('row', { name: /Caio Caixa/ })
    await ui.click(within(row).getByRole('button', { name: 'Ações para Caio Caixa' }))
    await ui.click(await screen.findByRole('menuitem', { name: 'Redefinir senha' }))
    const dialog = await screen.findByRole('dialog', { name: 'Redefinir senha' })
    await ui.type(within(dialog).getByLabelText('Senha provisória'), 'NovaProvisoria2026')
    await ui.click(within(dialog).getByRole('button', { name: 'Redefinir senha' }))

    await waitFor(() => expect(api.history.post).toHaveLength(1))
    expect(JSON.parse(api.history.post?.[0]?.data as string)).toEqual({ newPassword: 'NovaProvisoria2026' })
  })
})
