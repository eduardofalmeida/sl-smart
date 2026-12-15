import type MockAdapter from 'axios-mock-adapter'
import type { CurrentUser } from '@/features/auth/types'
import { useSessionStore } from '@/stores/session-store'

export const STORE_A = { id: '11111111-1111-4111-8111-111111111111', name: 'Loja Centro', slug: 'loja-centro', type: 'ADEGA', active: true } as const
export const STORE_B = { id: '22222222-2222-4222-8222-222222222222', name: 'Loja Praia', slug: 'loja-praia', type: 'BAR', active: true } as const

export const ALL_PERMISSIONS = [
  'PDV_ACCESS', 'PDV_DISCOUNT', 'PDV_CANCEL_ITEM', 'TAB_MANAGE', 'KITCHEN_VIEW', 'INVENTORY_VIEW', 'INVENTORY_ADJUST',
  'CASHIER_OPEN', 'CASHIER_WITHDRAW', 'FINANCE_VIEW', 'FINANCE_MANAGE', 'REPORTS_VIEW', 'DELIVERY_MANAGE',
  'CUSTOMERS_MANAGE',
  'USERS_MANAGE', 'STORES_MANAGE', 'SETTINGS_MANAGE', 'AUDIT_VIEW',
  'CATALOG_VIEW', 'CATALOG_MANAGE', 'PRICES_MANAGE',
]

export function ownerUser(overrides: Partial<CurrentUser> = {}): CurrentUser {
  return {
    id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    type: 'USER',
    fullName: 'Ana Proprietária',
    email: 'ana@adega.test',
    tenant: { id: 'tttttttt-tttt-4ttt-8ttt-tttttttttttt', tradeName: 'Adega Boa Vista', status: 'ACTIVE' },
    roles: ['OWNER'],
    permissions: ALL_PERMISSIONS,
    stores: [STORE_A, STORE_B],
    passwordChangeRequired: false,
    ...overrides,
  }
}

export function cashierUser(overrides: Partial<CurrentUser> = {}): CurrentUser {
  return ownerUser({
    id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc',
    fullName: 'Caio Caixa',
    email: 'caio@adega.test',
    roles: ['CASHIER'],
    permissions: ['PDV_ACCESS', 'CASHIER_OPEN', 'TAB_MANAGE', 'CATALOG_VIEW'],
    stores: [STORE_A],
    ...overrides,
  })
}

export function platformAdminUser(): CurrentUser {
  return {
    id: 'pppppppp-pppp-4ppp-8ppp-pppppppppppp',
    type: 'PLATFORM_ADMIN',
    fullName: 'Admin Plataforma',
    email: 'admin@plataforma.test',
    roles: [],
    permissions: [],
    stores: [],
    passwordChangeRequired: false,
  }
}

/** Simula uma sessão já autenticada (access token em memória) e responde `/auth/me` com o usuário informado. */
export function signIn(api: MockAdapter, user: CurrentUser = ownerUser()) {
  useSessionStore.setState({ accessToken: 'test-access-token', hasSession: true, activeStoreId: user.stores[0]?.id ?? null })
  api.onGet('/auth/me').reply(200, user)
}
