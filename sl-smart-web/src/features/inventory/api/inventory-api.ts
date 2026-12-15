import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'
import type { Address } from '@/features/stores/api/stores-api'
import type { MeasureUnit } from '@/features/catalog/api/catalog-api'

export const MOVEMENT_FILTER_REASONS = [
  'PURCHASE',
  'BONUS',
  'ADJUSTMENT_IN',
  'TRANSFER_IN',
  'COUNT_IN',
  'LOSS',
  'CONSUMPTION',
  'ADJUSTMENT_OUT',
  'TRANSFER_OUT',
  'COUNT_OUT',
  'SALE',
  'SALE_RETURN',
  'RESERVE',
  'RELEASE',
] as const

export const STOCK_REASONS = [
  'PURCHASE',
  'BONUS',
  'ADJUSTMENT_IN',
  'LOSS',
  'CONSUMPTION',
  'ADJUSTMENT_OUT',
] as const
export type ManualStockReason = (typeof STOCK_REASONS)[number]

export const TRANSFER_STATUSES = ['IN_TRANSIT', 'RECEIVED', 'CANCELLED'] as const
export type TransferStatus = (typeof TRANSFER_STATUSES)[number]

export const COUNT_STATUSES = ['DRAFT', 'APPLIED', 'CANCELLED'] as const
export type CountStatus = (typeof COUNT_STATUSES)[number]

export const PURCHASE_STATUSES = ['DRAFT', 'SENT', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'] as const
export type PurchaseStatus = (typeof PURCHASE_STATUSES)[number]

export interface Lot {
  id: string
  lotCode: string
  expiryDate?: string
  quantity: string
}

export interface Balance {
  variantId: string
  productId: string
  productName: string
  variantName?: string
  displayName: string
  code?: string
  unit: MeasureUnit
  quantity: string
  reservedQuantity: string
  available: string
  avgCost: string
  minStock?: string
  lowStock: boolean
  updatedAt?: string
  lots: Lot[]
}

export interface ExpiringLot {
  lotId: string
  variantId: string
  displayName: string
  lotCode: string
  expiryDate: string
  quantity: string
  expired: boolean
}

export interface StockAlerts {
  lowStock: Balance[]
  expiringLots: ExpiringLot[]
}

export interface Movement {
  id: string
  storeId: string
  variantId: string
  displayName: string
  direction: 'IN' | 'OUT'
  reason: string
  quantity: string
  unitCost?: string
  balanceAfter: string
  avgCostAfter: string
  lotId?: string
  lotCode?: string
  expiryDate?: string
  notes?: string
  createdAt: string
}

export interface MovementPayload {
  variantId: string
  reason: ManualStockReason
  quantity: string
  unitCost?: string
  lotCode?: string
  expiryDate?: string
  lotId?: string
  notes?: string
}

export interface Transfer {
  id: string
  number: string
  originStoreId: string
  originStoreName?: string
  destinationStoreId: string
  destinationStoreName?: string
  status: TransferStatus
  notes?: string
  items: Array<{ id: string; variantId: string; displayName?: string; quantity: string; lotId?: string }>
  createdAt: string
  updatedAt: string
  version: number
}

export interface Count {
  id: string
  number: string
  storeId: string
  status: CountStatus
  notes?: string
  countedAt?: string
  items: Array<{
    id: string
    variantId: string
    displayName?: string
    expectedQuantity: string
    countedQuantity?: string
  }>
  createdAt: string
  updatedAt: string
  version: number
}

export interface Supplier {
  id: string
  name: string
  tradeName?: string
  document?: string
  email?: string
  phone?: string
  notes?: string
  address?: Address
  active: boolean
  createdAt: string
  updatedAt: string
  version: number
}

export interface SupplierPayload {
  name: string
  tradeName?: string
  document?: string
  email?: string
  phone?: string
  notes?: string
  address?: Address
  version?: number
}

export interface PurchaseOrder {
  id: string
  number: string
  storeId: string
  supplierId: string
  supplierName?: string
  status: PurchaseStatus
  expectedDate?: string
  notes?: string
  items: Array<{
    id: string
    variantId: string
    displayName?: string
    quantity: string
    unitCost: string
    receivedQuantity: string
  }>
  createdAt: string
  updatedAt: string
  version: number
}

export const inventoryKeys = {
  balances: (search: string, alertsOnly: boolean, page: PageParams) =>
    ['stock', 'balances', search, alertsOnly, page] as const,
  alerts: ['stock', 'alerts'] as const,
  movements: (filters: Record<string, string | undefined>, page: PageParams) =>
    ['stock', 'movements', filters, page] as const,
  transfers: (status: string | undefined, page: PageParams) => ['stock', 'transfers', status, page] as const,
  transfer: (id: string) => ['stock', 'transfers', id] as const,
  counts: (status: string | undefined, page: PageParams) => ['stock', 'counts', status, page] as const,
  count: (id: string) => ['stock', 'counts', id] as const,
  suppliers: (search: string, active: string | undefined, page: PageParams) =>
    ['suppliers', search, active, page] as const,
  purchases: (status: string | undefined, page: PageParams) => ['purchases', status, page] as const,
  purchase: (id: string) => ['purchases', id] as const,
}

export const inventoryApi = {
  listBalances(search: string | undefined, page: PageParams, alertsOnly = false): Promise<Page<Balance>> {
    return apiClient
      .get<Page<Balance>>('/stock/balances', {
        params: compactParams({ search, alertsOnly: alertsOnly || undefined, ...page }),
      })
      .then((r) => r.data)
  },
  alerts(): Promise<StockAlerts> {
    return apiClient.get<StockAlerts>('/stock/alerts').then((r) => r.data)
  },
  listMovements(filters: { variantId?: string; reason?: string }, page: PageParams): Promise<Page<Movement>> {
    return apiClient
      .get<Page<Movement>>('/stock/movements', { params: compactParams({ ...filters, ...page }) })
      .then((r) => r.data)
  },
  createMovement(payload: MovementPayload): Promise<Movement> {
    return apiClient.post<Movement>('/stock/movements', payload).then((r) => r.data)
  },
  listTransfers(status: string | undefined, page: PageParams): Promise<Page<Transfer>> {
    return apiClient
      .get<Page<Transfer>>('/stock/transfers', { params: compactParams({ status, ...page }) })
      .then((r) => r.data)
  },
  getTransfer(id: string): Promise<Transfer> {
    return apiClient.get<Transfer>(`/stock/transfers/${id}`).then((r) => r.data)
  },
  createTransfer(payload: {
    destinationStoreId: string
    notes?: string
    items: Array<{ variantId: string; quantity: string }>
  }): Promise<Transfer> {
    return apiClient.post<Transfer>('/stock/transfers', payload).then((r) => r.data)
  },
  receiveTransfer(id: string): Promise<Transfer> {
    return apiClient.post<Transfer>(`/stock/transfers/${id}/receive`).then((r) => r.data)
  },
  cancelTransfer(id: string): Promise<Transfer> {
    return apiClient.post<Transfer>(`/stock/transfers/${id}/cancel`).then((r) => r.data)
  },
  listCounts(status: string | undefined, page: PageParams): Promise<Page<Count>> {
    return apiClient
      .get<Page<Count>>('/stock/counts', { params: compactParams({ status, ...page }) })
      .then((r) => r.data)
  },
  getCount(id: string): Promise<Count> {
    return apiClient.get<Count>(`/stock/counts/${id}`).then((r) => r.data)
  },
  createCount(payload: { notes?: string; items: Array<{ variantId: string; countedQuantity: string }> }): Promise<Count> {
    return apiClient.post<Count>('/stock/counts', payload).then((r) => r.data)
  },
  applyCount(id: string): Promise<Count> {
    return apiClient.post<Count>(`/stock/counts/${id}/apply`).then((r) => r.data)
  },
  cancelCount(id: string): Promise<Count> {
    return apiClient.post<Count>(`/stock/counts/${id}/cancel`).then((r) => r.data)
  },
  listSuppliers(search: string | undefined, active: boolean | undefined, page: PageParams): Promise<Page<Supplier>> {
    return apiClient
      .get<Page<Supplier>>('/suppliers', { params: compactParams({ search, active, ...page }) })
      .then((r) => r.data)
  },
  createSupplier(payload: SupplierPayload): Promise<Supplier> {
    return apiClient.post<Supplier>('/suppliers', payload).then((r) => r.data)
  },
  updateSupplier(id: string, payload: SupplierPayload): Promise<Supplier> {
    return apiClient.put<Supplier>(`/suppliers/${id}`, payload).then((r) => r.data)
  },
  activateSupplier(id: string): Promise<Supplier> {
    return apiClient.post<Supplier>(`/suppliers/${id}/activate`).then((r) => r.data)
  },
  deactivateSupplier(id: string): Promise<Supplier> {
    return apiClient.post<Supplier>(`/suppliers/${id}/deactivate`).then((r) => r.data)
  },
  listPurchases(status: string | undefined, page: PageParams): Promise<Page<PurchaseOrder>> {
    return apiClient
      .get<Page<PurchaseOrder>>('/purchase-orders', { params: compactParams({ status, ...page }) })
      .then((r) => r.data)
  },
  getPurchase(id: string): Promise<PurchaseOrder> {
    return apiClient.get<PurchaseOrder>(`/purchase-orders/${id}`).then((r) => r.data)
  },
  createPurchase(payload: {
    supplierId: string
    expectedDate?: string
    notes?: string
    items: Array<{ variantId: string; quantity: string; unitCost: string }>
  }): Promise<PurchaseOrder> {
    return apiClient.post<PurchaseOrder>('/purchase-orders', payload).then((r) => r.data)
  },
  sendPurchase(id: string): Promise<PurchaseOrder> {
    return apiClient.post<PurchaseOrder>(`/purchase-orders/${id}/send`).then((r) => r.data)
  },
  receivePurchase(
    id: string,
    items: Array<{ itemId: string; quantity: string; lotCode?: string; expiryDate?: string }>,
  ): Promise<PurchaseOrder> {
    return apiClient.post<PurchaseOrder>(`/purchase-orders/${id}/receive`, { items }).then((r) => r.data)
  },
  cancelPurchase(id: string): Promise<PurchaseOrder> {
    return apiClient.post<PurchaseOrder>(`/purchase-orders/${id}/cancel`).then((r) => r.data)
  },
  importPurchaseXml(file: File, confirm = false) {
    const body = new FormData()
    body.append('file', file)
    return apiClient
      .post<{
        accessKey: string
        supplierName?: string
        supplierDocument?: string
        matchedSupplierId?: string
        allItemsMatched: boolean
        items: Array<{
          code?: string
          ean?: string
          description?: string
          quantity: string
          unitCost: string
          matchedVariantId?: string
        }>
        purchaseOrderId?: string
        message: string
      }>(`/purchase-orders/import-xml?confirm=${confirm}`, body, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then((r) => r.data)
  },
}
