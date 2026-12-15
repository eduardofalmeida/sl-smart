export const PERMISSIONS = {
  pdvAccess: 'PDV_ACCESS',
  pdvDiscount: 'PDV_DISCOUNT',
  pdvCancelItem: 'PDV_CANCEL_ITEM',
  cashierOpen: 'CASHIER_OPEN',
  cashierWithdraw: 'CASHIER_WITHDRAW',
  usersManage: 'USERS_MANAGE',
  storesManage: 'STORES_MANAGE',
  settingsManage: 'SETTINGS_MANAGE',
  auditView: 'AUDIT_VIEW',
  catalogView: 'CATALOG_VIEW',
  catalogManage: 'CATALOG_MANAGE',
  pricesManage: 'PRICES_MANAGE',
  inventoryView: 'INVENTORY_VIEW',
  inventoryAdjust: 'INVENTORY_ADJUST',
  tabManage: 'TAB_MANAGE',
  kitchenView: 'KITCHEN_VIEW',
  deliveryManage: 'DELIVERY_MANAGE',
  customersManage: 'CUSTOMERS_MANAGE',
  financeView: 'FINANCE_VIEW',
  financeManage: 'FINANCE_MANAGE',
  reportsView: 'REPORTS_VIEW',
} as const

export type Permission = (typeof PERMISSIONS)[keyof typeof PERMISSIONS]

export type PrincipalType = 'USER' | 'PLATFORM_ADMIN'
export type StoreType = 'ADEGA' | 'BAR' | 'RESTAURANTE' | 'LANCHONETE' | 'PIZZARIA' | 'OUTRO'

export const STORE_TYPES: readonly StoreType[] = ['ADEGA', 'BAR', 'RESTAURANTE', 'LANCHONETE', 'PIZZARIA', 'OUTRO']

export interface StoreSummary {
  id: string
  name: string
  slug: string
  type: StoreType
  active: boolean
  /** Miniatura pública do logo, quando a loja tiver enviado. */
  logoUrl?: string
}

export interface TenantSummary {
  id: string
  tradeName: string
  status: 'ACTIVE' | 'SUSPENDED'
}

/** Perfil e autorizações atuais (GET /auth/me), recalculados pelo servidor a cada consulta. */
export interface CurrentUser {
  id: string
  type: PrincipalType
  fullName: string
  email: string
  tenant?: TenantSummary
  roles: string[]
  permissions: string[]
  stores: StoreSummary[]
  passwordChangeRequired: boolean
}

export interface AuthTokenResponse {
  accessToken: string
  tokenType: string
  expiresIn: number
  expiresAt: string
  passwordChangeRequired: boolean
}
