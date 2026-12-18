import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export type AccountStatus = 'OPEN' | 'SETTLED' | 'CANCELLED'
export type CategoryKind = 'INCOME' | 'COGS' | 'EXPENSE'
export type AgingKey = 'OVERDUE' | 'DUE_7' | 'DUE_30' | 'LATER'

export interface FinancialCategory {
  id: string
  code: string
  name: string
  kind: CategoryKind
  active: boolean
  version: number
}

export interface CostCenter {
  id: string
  code: string
  name: string
  active: boolean
  version: number
}

export interface AccountReceivable {
  id: string
  customerId: string
  categoryId: string
  costCenterId?: string
  description: string
  amount: string
  paidAmount: string
  dueDate: string
  status: AccountStatus
  saleId?: string
  settledAt?: string
  reconciledAt?: string
  recurrenceIntervalDays?: number
  attachmentName?: string
  notes?: string
  createdAt: string
  version: number
  customerName?: string
  categoryName?: string
  costCenterName?: string
}

export interface AccountPayable {
  id: string
  supplierId?: string
  categoryId: string
  costCenterId?: string
  description: string
  amount: string
  paidAmount: string
  dueDate: string
  status: AccountStatus
  purchaseOrderId?: string
  settledAt?: string
  reconciledAt?: string
  recurrenceIntervalDays?: number
  attachmentName?: string
  notes?: string
  createdAt: string
  version: number
  supplierName?: string
  categoryName?: string
  costCenterName?: string
}

export interface Commission {
  id: string
  saleId: string
  operatorId: string
  amount: string
  status: AccountStatus
  settledAt?: string
  createdAt: string
  operatorName?: string
}

export interface CashFlow {
  from: string
  to: string
  inflows: string
  outflows: string
  net: string
}

export interface Dre {
  from: string
  to: string
  revenue: string
  cogs: string
  expenses: string
  profit: string
  commissions: string
  /** Taxa de serviço, já dentro de revenue (D-124). */
  serviceFees?: string
}

export interface AgingBucket {
  key: AgingKey
  amount: string
  count: number
}

export interface FinanceReading {
  position: {
    openReceivables: string
    openPayables: string
    overdueReceivables: string
    overduePayables: string
    receivableAging: AgingBucket[]
    payableAging: AgingBucket[]
  }
  dre: Dre
  flow: {
    saleInflows: string
    receivableInflows: string
    payableOutflows: string
    commissionOutflows: string
    inflows: string
    outflows: string
    net: string
  }
  settledByCategory: Array<{ name: string; kind: CategoryKind | string; amount: string }>
  openReceivablesByCustomer: Array<{ id: string; name?: string; amount: string }>
  movements: Array<{ occurredAt: string; direction: 'IN' | 'OUT'; source: string; description: string; amount: string }>
  movementsTruncated: boolean
}

export interface AccountPayload {
  customerId?: string
  supplierId?: string
  categoryId: string
  costCenterId?: string
  description: string
  amount: string
  dueDate: string
  recurrenceIntervalDays?: number
  attachmentName?: string
  notes?: string
}

export interface AccountListParams extends PageParams {
  status?: AccountStatus
  search?: string
  overdue?: boolean
}

export const financeKeys = {
  receivables: (params: AccountListParams) => ['finance', 'receivables', params] as const,
  payables: (params: AccountListParams) => ['finance', 'payables', params] as const,
  commissions: (params: AccountListParams) => ['finance', 'commissions', params] as const,
  categories: ['finance', 'categories'] as const,
  costCenters: ['finance', 'cost-centers'] as const,
  suppliers: ['finance', 'supplier-options'] as const,
  cashFlow: (from: string, to: string, allStores: boolean) => ['finance', 'cash-flow', from, to, allStores] as const,
  dre: (from: string, to: string, allStores: boolean) => ['finance', 'dre', from, to, allStores] as const,
  reading: (from: string, to: string, allStores: boolean) => ['finance', 'reading', from, to, allStores] as const,
  settings: ['finance', 'settings'] as const,
}

export const financeApi = {
  listReceivables(params: AccountListParams) {
    return apiClient
      .get<Page<AccountReceivable>>('/finance/receivables', { params: compactParams({ ...params }) })
      .then((r) => r.data)
  },
  createReceivable(payload: AccountPayload) {
    return apiClient.post<AccountReceivable>('/finance/receivables', payload).then((r) => r.data)
  },
  settleReceivable(id: string) {
    return apiClient.post<AccountReceivable>(`/finance/receivables/${id}/settle`).then((r) => r.data)
  },
  reconcileReceivable(id: string) {
    return apiClient.post<AccountReceivable>(`/finance/receivables/${id}/reconcile`).then((r) => r.data)
  },
  listPayables(params: AccountListParams) {
    return apiClient.get<Page<AccountPayable>>('/finance/payables', { params: compactParams({ ...params }) }).then((r) => r.data)
  },
  createPayable(payload: AccountPayload) {
    return apiClient.post<AccountPayable>('/finance/payables', payload).then((r) => r.data)
  },
  settlePayable(id: string) {
    return apiClient.post<AccountPayable>(`/finance/payables/${id}/settle`).then((r) => r.data)
  },
  reconcilePayable(id: string) {
    return apiClient.post<AccountPayable>(`/finance/payables/${id}/reconcile`).then((r) => r.data)
  },
  listCommissions(params: AccountListParams) {
    return apiClient.get<Page<Commission>>('/finance/commissions', { params: compactParams({ ...params }) }).then((r) => r.data)
  },
  settleCommission(id: string) {
    return apiClient.post<Commission>(`/finance/commissions/${id}/settle`).then((r) => r.data)
  },
  categories() {
    return apiClient.get<FinancialCategory[]>('/finance/categories').then((r) => r.data)
  },
  createCategory(payload: { code: string; name: string; kind: CategoryKind }) {
    return apiClient.post<FinancialCategory>('/finance/categories', payload).then((r) => r.data)
  },
  activateCategory(id: string) {
    return apiClient.post<FinancialCategory>(`/finance/categories/${id}/activate`).then((r) => r.data)
  },
  deactivateCategory(id: string) {
    return apiClient.post<FinancialCategory>(`/finance/categories/${id}/deactivate`).then((r) => r.data)
  },
  costCenters() {
    return apiClient.get<CostCenter[]>('/finance/cost-centers').then((r) => r.data)
  },
  createCostCenter(payload: { code: string; name: string }) {
    return apiClient.post<CostCenter>('/finance/cost-centers', payload).then((r) => r.data)
  },
  activateCostCenter(id: string) {
    return apiClient.post<CostCenter>(`/finance/cost-centers/${id}/activate`).then((r) => r.data)
  },
  deactivateCostCenter(id: string) {
    return apiClient.post<CostCenter>(`/finance/cost-centers/${id}/deactivate`).then((r) => r.data)
  },
  supplierOptions() {
    return apiClient.get<Array<{ id: string; name: string }>>('/finance/supplier-options').then((r) => r.data)
  },
  cashFlow(from: string, to: string, allStores: boolean) {
    return apiClient.get<CashFlow>('/finance/cash-flow', { params: compactParams({ from, to, allStores }) }).then((r) => r.data)
  },
  dre(from: string, to: string, allStores: boolean) {
    return apiClient.get<Dre>('/finance/dre', { params: compactParams({ from, to, allStores }) }).then((r) => r.data)
  },
  reading(from: string, to: string, allStores: boolean) {
    return apiClient
      .get<FinanceReading>('/finance/reading', { params: compactParams({ from, to, allStores }) })
      .then((r) => r.data)
  },
  settings() {
    return apiClient.get<{ commissionPercent: string }>('/finance/settings').then((r) => r.data)
  },
  updateSettings(commissionPercent: string) {
    return apiClient.put<{ commissionPercent: string }>('/finance/settings', { commissionPercent }).then((r) => r.data)
  },
}
