import { apiClient } from '@/lib/api/client'
import type { PaymentMethod, Sale, StoreItem } from '@/features/pos/api/pos-api'

export interface OfflineSnapshot {
  generatedAt: string
  storeId: string
  items: StoreItem[]
  paymentMethods: PaymentMethod[]
}

export interface OfflineSaleRequest {
  items: Array<{ variantId: string; quantity: string; notes?: string; addonIds?: string[] }>
  discountAmount?: string
  surchargeAmount?: string
  customerId?: string
  customerDocument?: string
  pin?: string
  payments: Array<{ paymentMethodId: string; amount: string; receivedAmount?: string }>
}

export const offlineKeys = {
  snapshot: ['offline', 'snapshot'] as const,
  queue: ['offline', 'queue'] as const,
}

export const offlineApi = {
  async snapshot(): Promise<OfflineSnapshot> {
    const { data } = await apiClient.get<OfflineSnapshot>('/offline/snapshot')
    return data
  },
  async syncSale(payload: OfflineSaleRequest, key: string): Promise<Sale> {
    const { data } = await apiClient.post<Sale>('/offline/sales', payload, {
      headers: { 'Idempotency-Key': key },
    })
    return data
  },
}

export function isOfflinePayment(method: PaymentMethod): boolean {
  return method.active && !method.requiresConfirmation
    && method.kind !== 'PIX' && method.kind !== 'CREDIT' && method.kind !== 'DEBIT'
}
