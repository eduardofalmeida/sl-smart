import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'
import type { Money } from '@/features/catalog/api/catalog-api'
import type { Sale } from '@/features/pos/api/pos-api'

export type TableStatus = 'FREE' | 'OCCUPIED' | 'AWAITING_PAYMENT' | 'RESERVED'
export type TabType = 'TABLE' | 'STANDALONE' | 'NOMINAL' | 'QR_CODE' | 'ID_CARD' | 'DELIVERY'
export type TabStatus = 'OPEN' | 'AWAITING_PAYMENT' | 'CLOSED' | 'CANCELLED'
export type TabItemStatus = 'PENDING' | 'SENT' | 'PREPARING' | 'READY' | 'DELIVERED' | 'CANCELLED' | 'BILLED'

export interface DiningTable {
  id: string
  storeId: string
  name: string
  seats: number
  status: TableStatus
  posX: number
  posY: number
  active: boolean
  qrToken?: string | null
  openTabId?: string | null
  openTabNumber?: string | null
  version: number
}

export interface TabItem {
  id: string
  variantId: string
  productId: string
  displayName: string
  quantity: Money
  unitPrice: Money
  addonTotal: Money
  lineTotal: Money
  notes?: string
  status: TabItemStatus
  sendToKitchen: boolean
  alerted: boolean
  billed: boolean
  sentAt?: string
  addons: Array<{ addonId: string; name: string; price: Money }>
}

export interface Tab {
  id: string
  storeId: string
  type: TabType
  status: TabStatus
  number: string
  tableId?: string | null
  tableName?: string | null
  guestName?: string | null
  cardCode?: string | null
  qrToken?: string | null
  covers: number
  notes?: string
  customerDocument?: string | null
  subtotal: Money
  discountAmount: Money
  surchargeAmount: Money
  total: Money
  items: TabItem[]
  sale?: Sale | null
  createdAt: string
  version: number
}

export interface KitchenStation {
  id: string
  name: string
  code: string
  alertAfterMinutes: number
  sortOrder: number
  active: boolean
  version: number
}

export interface KitchenTicket {
  id: string
  stationId: string
  stationName: string
  tabId: string
  tabNumber: string
  tableName?: string | null
  number: string
  status: 'NEW' | 'PREPARING' | 'READY' | 'DELIVERED' | 'CANCELLED'
  overdue: boolean
  alerted: boolean
  createdAt: string
  items: Array<{
    id: string
    tabItemId: string
    displayName: string
    quantity: Money
    notes?: string
    addons?: string
    status: KitchenTicket['status']
    alerted: boolean
    overdue: boolean
  }>
}

export const diningKeys = {
  tables: ['dining', 'tables'] as const,
  tabs: (status?: string) => ['dining', 'tabs', status] as const,
  tab: (id: string) => ['dining', 'tab', id] as const,
  stations: ['kitchen', 'stations'] as const,
  tickets: (stationId?: string) => ['kitchen', 'tickets', stationId] as const,
}

function idempotent(key: string) {
  return { headers: { 'Idempotency-Key': key } }
}

export const diningApi = {
  async listTables(): Promise<DiningTable[]> {
    const { data } = await apiClient.get<DiningTable[]>('/dining-tables')
    return data
  },
  async createTable(payload: { name: string; seats: number }): Promise<DiningTable> {
    const { data } = await apiClient.post<DiningTable>('/dining-tables', payload)
    return data
  },
  async reserve(id: string): Promise<DiningTable> {
    const { data } = await apiClient.post<DiningTable>(`/dining-tables/${id}/reserve`)
    return data
  },
  async unreserve(id: string): Promise<DiningTable> {
    const { data } = await apiClient.post<DiningTable>(`/dining-tables/${id}/unreserve`)
    return data
  },
  async listTabs(status: TabStatus | undefined, page: PageParams): Promise<Page<Tab>> {
    const { data } = await apiClient.get<Page<Tab>>('/tabs', {
      params: compactParams({ status, page: page.page, size: page.size, sort: 'createdAt,desc' }),
    })
    return data
  },
  async getTab(id: string): Promise<Tab> {
    const { data } = await apiClient.get<Tab>(`/tabs/${id}`)
    return data
  },
  async open(payload: Record<string, unknown>): Promise<Tab> {
    const { data } = await apiClient.post<Tab>('/tabs', payload)
    return data
  },
  async addItem(id: string, payload: Record<string, unknown>): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/items`, payload)
    return data
  },
  async send(id: string, itemIds: string[], stationId?: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/send`, { itemIds, stationId })
    return data
  },
  async requestCheck(id: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/check`)
    return data
  },
  async resume(id: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/resume`)
    return data
  },
  async close(id: string, payload: Record<string, unknown>, key: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/close`, payload, idempotent(key))
    return data
  },
  async cancel(id: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/cancel`)
    return data
  },
  async transfer(id: string, tableId: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/transfer`, { tableId })
    return data
  },
  async split(id: string, itemIds: string[]): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/split`, { itemIds })
    return data
  },
  async cancelItem(id: string, itemId: string): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/items/${itemId}/cancel`)
    return data
  },
}

export const kitchenApi = {
  async listStations(): Promise<KitchenStation[]> {
    const { data } = await apiClient.get<KitchenStation[]>('/kitchen/stations')
    return data
  },
  async listTickets(stationId?: string): Promise<KitchenTicket[]> {
    const { data } = await apiClient.get<KitchenTicket[]>('/kitchen/tickets', {
      params: compactParams({ stationId }),
    })
    return data
  },
  async advance(id: string, status: KitchenTicket['status']): Promise<KitchenTicket> {
    const { data } = await apiClient.post<KitchenTicket>(`/kitchen/tickets/${id}/advance`, { status })
    return data
  },
}
