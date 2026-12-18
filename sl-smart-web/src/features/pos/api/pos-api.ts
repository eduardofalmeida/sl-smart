import type { QueryClient } from '@tanstack/react-query'
import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'
import type { Money } from '@/features/catalog/api/catalog-api'
import { offlineKeys } from '@/features/offline/api/offline-api'

export type PaymentKind = 'CASH' | 'PIX' | 'DEBIT' | 'CREDIT' | 'MEAL_VOUCHER' | 'STORE_CREDIT'
export type PaymentStatus = 'PENDING' | 'CONFIRMED' | 'CANCELLED'
export type SaleStatus = 'SUSPENDED' | 'AWAITING_PAYMENT' | 'COMPLETED' | 'CANCELLED'
export type CashSessionStatus = 'OPEN' | 'CLOSED'
export type CashMovementType = 'OPENING' | 'SUPPLY' | 'WITHDRAW' | 'SALE_CASH' | 'SALE_REFUND'

export interface StoreItem {
  variantId: string
  productId: string
  productName: string
  variantName?: string
  displayName: string
  code?: string
  barcodes: string[]
  categoryId?: string
  categoryName?: string
  type: string
  unit: string
  ageRestricted: boolean
  sendToKitchen: boolean
  price: Money
  thumbnailUrl?: string
  promotion?: { id: string; name: string }
}

export interface PaymentMethod {
  id: string
  name: string
  kind: PaymentKind
  opensDrawer: boolean
  requiresConfirmation: boolean
  active: boolean
  sortOrder: number
  version: number
}

export interface CashMovement {
  id: string
  type: CashMovementType
  amount: Money
  notes?: string
  saleId?: string
  createdAt: string
}

export interface CashSession {
  id: string
  storeId: string
  registerId: string
  registerName: string
  openedBy: string
  openedAt: string
  closedAt?: string
  status: CashSessionStatus
  openingFund: Money
  expectedCash?: Money | null
  countedCash?: Money | null
  difference?: Money | null
  notes?: string
  /** Taxa de serviço das vendas concluídas na sessão (D-124). */
  serviceFeeTotal?: Money
  movements: CashMovement[]
  version: number
}

export interface CashRegister {
  id: string
  storeId: string
  name: string
  active: boolean
  version: number
}

export interface PosCategory {
  id: string
  name: string
  parentId?: string | null
}

export interface PosContext {
  session: CashSession | null
  operator: { maxDiscountPercent?: Money | null; hasOperationPin: boolean }
  paymentMethods: PaymentMethod[]
  categories: PosCategory[]
  favoriteVariantIds: string[]
}

export interface SaleItemAddon {
  addonId: string
  name: string
  price: Money
}

export interface SaleItem {
  id: string
  variantId: string
  productId: string
  displayName: string
  quantity: Money
  unitPrice: Money
  addonTotal: Money
  lineTotal: Money
  notes?: string
  addons: SaleItemAddon[]
}

export interface SalePayment {
  id: string
  paymentMethodId: string
  kind: PaymentKind
  amount: Money
  receivedAmount?: Money | null
  changeAmount: Money
  status: PaymentStatus
}

export interface Sale {
  id: string
  sessionId: string
  number: string
  status: SaleStatus
  customerId?: string
  customerDocument?: string
  notes?: string
  subtotal: Money
  discountAmount: Money
  surchargeAmount: Money
  /** Taxa de serviço da comanda, separada do acréscimo (D-124). */
  serviceFeeAmount?: Money
  total: Money
  changeAmount: Money
  /** Insumos que faltaram nesta venda; só vem quando a loja avisa e vende (D-126). */
  stockWarnings?: string[]
  items: SaleItem[]
  payments: SalePayment[]
  createdAt: string
}

export interface AddonGroup {
  id: string
  name: string
  minSelect: number
  maxSelect: number
  options: Array<{ id: string; name: string; price: Money; active: boolean }>
}

export interface PosItem {
  item: StoreItem
  addonGroups: AddonGroup[]
  /** Ingredientes da ficha técnica, para atalhos "Sem X" na observação (D-126). */
  ingredients?: string[]
}

export const posKeys = {
  context: ['pos', 'context'] as const,
  categories: ['pos', 'categories'] as const,
  currentSession: ['cash', 'current'] as const,
  items: (search: string, categoryId?: string) => ['pos', 'items', search, categoryId] as const,
  item: (id: string) => ['pos', 'item', id] as const,
  sales: (status?: string) => ['pos', 'sales', status] as const,
  registers: ['cash', 'registers'] as const,
  sessions: (status?: string) => ['cash', 'sessions', status] as const,
  methods: ['cash', 'methods'] as const,
}

function idempotent(key: string) {
  return { headers: { 'Idempotency-Key': key } }
}

/** Descarta a lista de venda em cache. Produto, variação ou categoria inativos deixam de aparecer no PDV e na comanda. */
export function refreshSellableCatalog(queryClient: QueryClient): Promise<void> {
  return Promise.all([
    queryClient.resetQueries({ queryKey: ['pos', 'items'] }),
    queryClient.resetQueries({ queryKey: ['pos', 'item'] }),
    queryClient.resetQueries({ queryKey: offlineKeys.snapshot }),
    queryClient.resetQueries({ queryKey: ['dining', 'catalog'] }),
  ]).then(() => undefined)
}

export const posApi = {
  async context(): Promise<PosContext> {
    const { data } = await apiClient.get<PosContext>('/pos/context')
    return data
  },
  /** Categorias ativas para filtrar a venda; liberado também a quem só opera comandas. */
  async categories(): Promise<PosCategory[]> {
    const { data } = await apiClient.get<PosCategory[]>('/pos/categories')
    return data
  },
  async listItems(search: string, categoryId: string | undefined, page: PageParams): Promise<Page<StoreItem>> {
    const { data } = await apiClient.get<Page<StoreItem>>('/catalog/store-items', {
      params: compactParams({ search, categoryId, page: page.page, size: page.size, sort: 'name,asc' }),
    })
    return data
  },
  async item(variantId: string): Promise<PosItem> {
    const { data } = await apiClient.get<PosItem>(`/pos/items/${variantId}`)
    return data
  },
  async addFavorite(variantId: string): Promise<string[]> {
    const { data } = await apiClient.post<string[]>('/pos/favorites', { variantId })
    return data
  },
  async removeFavorite(variantId: string): Promise<string[]> {
    const { data } = await apiClient.delete<string[]>(`/pos/favorites/${variantId}`)
    return data
  },
  async createSale(payload: Record<string, unknown>, key: string): Promise<Sale> {
    const { data } = await apiClient.post<Sale>('/sales', payload, idempotent(key))
    return data
  },
  async paySale(id: string, payload: Record<string, unknown>, key: string): Promise<Sale> {
    const { data } = await apiClient.post<Sale>(`/sales/${id}/pay`, payload, idempotent(key))
    return data
  },
  async confirmPayment(id: string): Promise<Sale> {
    const { data } = await apiClient.post<Sale>(`/payments/${id}/confirm`)
    return data
  },
  async cancelSale(id: string, reason: string, pin?: string): Promise<Sale> {
    const { data } = await apiClient.post<Sale>(`/sales/${id}/cancel`, { reason, pin })
    return data
  },
  async listSales(status: SaleStatus | undefined, page: PageParams): Promise<Page<Sale>> {
    const { data } = await apiClient.get<Page<Sale>>('/sales', {
      params: compactParams({ status, page: page.page, size: page.size, sort: 'createdAt,desc' }),
    })
    return data
  },
}

export const cashApi = {
  async listRegisters(): Promise<CashRegister[]> {
    const { data } = await apiClient.get<CashRegister[]>('/cash/registers')
    return data
  },
  async createRegister(name: string): Promise<CashRegister> {
    const { data } = await apiClient.post<CashRegister>('/cash/registers', { name })
    return data
  },
  async updateRegister(id: string, name: string, version: number): Promise<CashRegister> {
    const { data } = await apiClient.put<CashRegister>(`/cash/registers/${id}`, { name, version })
    return data
  },
  async activateRegister(id: string): Promise<CashRegister> {
    const { data } = await apiClient.post<CashRegister>(`/cash/registers/${id}/activate`)
    return data
  },
  async deactivateRegister(id: string): Promise<CashRegister> {
    const { data } = await apiClient.post<CashRegister>(`/cash/registers/${id}/deactivate`)
    return data
  },
  async currentSession(): Promise<CashSession | null> {
    const { data } = await apiClient.get<CashSession | null>('/cash/sessions/current')
    return data
  },
  async listSessions(status: CashSessionStatus | undefined, page: PageParams): Promise<Page<CashSession>> {
    const { data } = await apiClient.get<Page<CashSession>>('/cash/sessions', {
      params: compactParams({ status, page: page.page, size: page.size, sort: 'openedAt,desc' }),
    })
    return data
  },
  async openSession(registerId: string, openingFund: string): Promise<CashSession> {
    const { data } = await apiClient.post<CashSession>('/cash/sessions', { registerId, openingFund })
    return data
  },
  async supply(id: string, amount: string, notes?: string): Promise<CashSession> {
    const { data } = await apiClient.post<CashSession>(`/cash/sessions/${id}/supply`, { amount, notes })
    return data
  },
  async withdraw(id: string, amount: string, notes?: string, pin?: string): Promise<CashSession> {
    const { data } = await apiClient.post<CashSession>(`/cash/sessions/${id}/withdraw`, { amount, notes, pin })
    return data
  },
  async close(id: string, countedCash: string): Promise<CashSession> {
    const { data } = await apiClient.post<CashSession>(`/cash/sessions/${id}/close`, { countedCash })
    return data
  },
  async reopen(id: string, reason: string): Promise<CashSession> {
    const { data } = await apiClient.post<CashSession>(`/cash/sessions/${id}/reopen`, { reason })
    return data
  },
  async listMethods(): Promise<PaymentMethod[]> {
    const { data } = await apiClient.get<PaymentMethod[]>('/payment-methods')
    return data
  },
  async createMethod(payload: {
    name: string
    kind: PaymentKind
    opensDrawer: boolean
    requiresConfirmation: boolean
    sortOrder: number
  }): Promise<PaymentMethod> {
    const { data } = await apiClient.post<PaymentMethod>('/payment-methods', payload)
    return data
  },
  async updateMethod(id: string, payload: {
    name: string
    kind: PaymentKind
    opensDrawer: boolean
    requiresConfirmation: boolean
    sortOrder: number
    version: number
  }): Promise<PaymentMethod> {
    const { data } = await apiClient.put<PaymentMethod>(`/payment-methods/${id}`, payload)
    return data
  },
  async activateMethod(id: string): Promise<PaymentMethod> {
    const { data } = await apiClient.post<PaymentMethod>(`/payment-methods/${id}/activate`)
    return data
  },
  async deactivateMethod(id: string): Promise<PaymentMethod> {
    const { data } = await apiClient.post<PaymentMethod>(`/payment-methods/${id}/deactivate`)
    return data
  },
}
