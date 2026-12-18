import { apiClient } from '@/lib/api/client'
import type { Money } from '@/features/catalog/api/catalog-api'
import type { StoreItem } from '@/features/pos/api/pos-api'
import type { Tab } from '@/features/dining/api/dining-api'

export interface ReplenishmentItem {
  variantId: string
  productName: string
  variantName?: string | null
  quantity: Money
  minStock: Money
  suggested: Money
  /** Fornecedor preferido (D-127); ausente quando a variação não tem. */
  supplierId?: string
  supplierName?: string
  supplierCode?: string
  lastCost?: Money
  purchaseUnit?: string
  purchaseFactor?: Money
  leadTimeDays?: number
}

/** Totem por link de dispositivo (D-129). `token` só vem na criação. */
export interface KioskDevice {
  id: string
  name: string
  active: boolean
  lastUsedAt?: string
  createdAt: string
  revokedAt?: string
  token?: string
}

export interface KioskMenu {
  storeName: string
  deviceName: string
  items: StoreItem[]
}

export interface KioskOrderPlaced {
  number: string
  guestName: string
  total: Money
  items: number
}

export interface UpsellItem {
  variantId: string
  displayName: string
  times: number
}

export interface AssistantQuery {
  key: string
  title: string
  description: string
}

export interface AssistantAnswer {
  key: string
  title: string
  data: Record<string, unknown>
}

export interface PublicTable {
  tableId: string
  tableName: string
  qrToken: string
  storeSlug: string
  storeName: string
  menu: StoreItem[]
}

export const experienceKeys = {
  replenishment: ['insights', 'replenishment'] as const,
  upsell: (variantId: string) => ['insights', 'upsell', variantId] as const,
  queries: ['assistant', 'queries'] as const,
  ask: (key: string) => ['assistant', 'ask', key] as const,
  table: (token: string) => ['public', 'table', token] as const,
  kiosk: (token: string) => ['public', 'kiosk', token] as const,
  kioskDevices: ['kiosk', 'devices'] as const,
}

export const experienceApi = {
  async replenishment(): Promise<ReplenishmentItem[]> {
    const { data } = await apiClient.get<ReplenishmentItem[]>('/insights/replenishment')
    return data
  },
  async upsell(variantId: string): Promise<UpsellItem[]> {
    const { data } = await apiClient.get<UpsellItem[]>('/insights/upsell', { params: { variantId } })
    return data
  },
  async queries(): Promise<AssistantQuery[]> {
    const { data } = await apiClient.get<AssistantQuery[]>('/assistant/queries')
    return data
  },
  async ask(payload: { key?: string; prompt?: string; allStores?: boolean }): Promise<AssistantAnswer> {
    const { data } = await apiClient.post<AssistantAnswer>('/assistant/ask', {
      key: payload.key,
      prompt: payload.prompt,
      allStores: payload.allStores ?? false,
    })
    return data
  },
  async kioskMenu(token: string): Promise<KioskMenu> {
    const { data } = await apiClient.get<KioskMenu>(`/public/kiosk/${token}`, { skipAuthHeader: true, skipStoreHeader: true })
    return data
  },
  async kioskOrder(token: string, payload: { guestName: string; items: Array<{ variantId: string; quantity: string }> }, key: string): Promise<KioskOrderPlaced> {
    const { data } = await apiClient.post<KioskOrderPlaced>(`/public/kiosk/${token}/orders`, payload, {
      skipAuthHeader: true,
      skipStoreHeader: true,
      headers: { 'Idempotency-Key': key },
    })
    return data
  },
  async kioskDevices(): Promise<KioskDevice[]> {
    const { data } = await apiClient.get<KioskDevice[]>('/kiosk/devices')
    return data
  },
  async createKioskDevice(name: string): Promise<KioskDevice> {
    const { data } = await apiClient.post<KioskDevice>('/kiosk/devices', { name })
    return data
  },
  async revokeKioskDevice(id: string): Promise<KioskDevice> {
    const { data } = await apiClient.post<KioskDevice>(`/kiosk/devices/${id}/revoke`, {})
    return data
  },
  async publicTable(token: string): Promise<PublicTable> {
    const { data } = await apiClient.get<PublicTable>(`/public/tables/${token}`, { skipAuthHeader: true, skipStoreHeader: true })
    return data
  },
  async publicOrder(token: string, payload: { guestName?: string; items: Array<{ variantId: string; quantity: string }> }, key: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/public/tables/${token}/orders`, payload, {
      skipAuthHeader: true,
      skipStoreHeader: true,
      headers: { 'Idempotency-Key': key },
    })
    return data
  },
}
