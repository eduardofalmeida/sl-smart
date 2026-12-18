import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'
import type { Money } from '@/features/catalog/api/catalog-api'
import type { Sale } from '@/features/pos/api/pos-api'

export type TableStatus = 'FREE' | 'OCCUPIED' | 'AWAITING_PAYMENT' | 'RESERVED'
export type TabType = 'TABLE' | 'STANDALONE' | 'NOMINAL' | 'QR_CODE' | 'ID_CARD' | 'DELIVERY' | 'KIOSK'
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
  /** A mais antiga das comandas abertas; a mesa pode ter várias (D-125). */
  openTabId?: string | null
  openTabNumber?: string | null
  openTabCount?: number
  openTotal?: Money
  openTabs?: TableOpenTab[]
  version: number
}

export interface TableOpenTab {
  id: string
  number: string
  guestName?: string | null
  status: TabStatus
  total: Money
}

/** Comandas abertas da mesa e o total dela (D-125). */
export interface TableTabs {
  tableId: string
  tableName: string
  status: TableStatus
  tabs: Tab[]
  subtotal: Money
  serviceFee: Money
  total: Money
}

export interface CloseTableResult {
  tableId: string
  tabs: Tab[]
  total: Money
  changeAmount: Money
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
  serviceFeeExempt?: boolean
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
  customerId?: string | null
  customerName?: string | null
  subtotal: Money
  discountAmount: Money
  surchargeAmount: Money
  /** Percentual gravado na abertura; ausente = comanda sem taxa de serviço (D-124). */
  serviceFeePercent?: Money | null
  serviceFeeWaived?: boolean
  serviceFeeReason?: string | null
  serviceFeeAmount?: Money
  total: Money
  items: TabItem[]
  sale?: Sale | null
  createdAt: string
  version: number
}

export interface ServiceFeeSettings {
  enabled: boolean
  percent: Money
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
  tableTabs: (id: string) => ['dining', 'table-tabs', id] as const,
  stations: ['kitchen', 'stations'] as const,
  serviceFee: ['dining', 'service-fee'] as const,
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
  async setServiceFee(id: string, waived: boolean, reason: string): Promise<Tab> {
    const { data } = await apiClient.put<Tab>(`/tabs/${id}/service-fee`, { waived, reason })
    return data
  },
  async serviceFeeSettings(): Promise<ServiceFeeSettings> {
    const { data } = await apiClient.get<ServiceFeeSettings>('/dining/service-fee')
    return data
  },
  async updateServiceFeeSettings(payload: ServiceFeeSettings): Promise<ServiceFeeSettings> {
    const { data } = await apiClient.put<ServiceFeeSettings>('/dining/service-fee', payload)
    return data
  },
  async linkCustomer(id: string, customerId: string | null): Promise<Tab> {
    const { data } = await apiClient.put<Tab>(`/tabs/${id}/customer`, { customerId })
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
  async moveItems(id: string, targetTabId: string, itemIds: string[]): Promise<Tab> {
    const { data } = await apiClient.post<Tab>(`/tabs/${id}/items/move`, { targetTabId, itemIds })
    return data
  },
  async tableTabs(tableId: string): Promise<TableTabs> {
    const { data } = await apiClient.get<TableTabs>(`/dining-tables/${tableId}/tabs`)
    return data
  },
  async checkTable(tableId: string): Promise<TableTabs> {
    const { data } = await apiClient.post<TableTabs>(`/dining-tables/${tableId}/check`)
    return data
  },
  async closeTable(tableId: string, payload: Record<string, unknown>, key: string): Promise<CloseTableResult> {
    const { data } = await apiClient.post<CloseTableResult>(`/dining-tables/${tableId}/close`, payload, idempotent(key))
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

export interface KitchenStationPayload {
  name: string
  code: string
  alertAfterMinutes: number
  sortOrder: number
  version?: number
}

export const kitchenApi = {
  async listStations(): Promise<KitchenStation[]> {
    const { data } = await apiClient.get<KitchenStation[]>('/kitchen/stations')
    return data
  },
  async createStation(payload: KitchenStationPayload): Promise<KitchenStation> {
    const { data } = await apiClient.post<KitchenStation>('/kitchen/stations', payload)
    return data
  },
  async updateStation(id: string, payload: KitchenStationPayload): Promise<KitchenStation> {
    const { data } = await apiClient.put<KitchenStation>(`/kitchen/stations/${id}`, payload)
    return data
  },
  async activateStation(id: string): Promise<KitchenStation> {
    const { data } = await apiClient.post<KitchenStation>(`/kitchen/stations/${id}/activate`)
    return data
  },
  async deactivateStation(id: string): Promise<KitchenStation> {
    const { data } = await apiClient.post<KitchenStation>(`/kitchen/stations/${id}/deactivate`)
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
