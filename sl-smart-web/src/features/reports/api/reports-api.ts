import { apiClient } from '@/lib/api/client'
import { compactParams } from '@/lib/api/types'

export type ReportKind =
  | 'SALES'
  | 'PRODUCTS'
  | 'STOCK'
  | 'CASH'
  | 'FINANCE'
  | 'DELIVERY'
  | 'COMMISSIONS'
  | 'AUDIT'
  | 'MARGIN'
  | 'ABC'
  | 'SERVICE_FEES'

export interface NamedAmount {
  name: string
  amount: string
  count: number
}

export interface HourAmount {
  hour: number
  amount: string
  count: number
}

export interface Dashboard {
  from: string
  to: string
  sales: {
    revenue: string
    count: number
    averageTicket: string
    byPayment: NamedAmount[]
    byChannel: NamedAmount[]
    byHour: HourAmount[]
  }
  topProducts: NamedAmount[]
  stock: { lowStock: number; stockouts: number; inventoryValue: string | number; losses: string | number }
  finance: { openReceivables: string; openPayables: string; projectedBalance: string; estimatedProfit: string }
  operations: { occupiedTables: number; openTabs: number; openDeliveries: number; openCashSessions: number }
  team: Array<{ operatorId: string; operatorName: string; sales: string; cancellations: number; discounts: string }>
}

export interface ReportTable {
  kind: ReportKind
  from: string
  to: string
  headers: string[]
  rows: string[][]
}

export const reportsKeys = {
  dashboard: (from: string, to: string, allStores: boolean) => ['reports', 'dashboard', from, to, allStores] as const,
  table: (kind: ReportKind, from: string, to: string, allStores: boolean) =>
    ['reports', 'table', kind, from, to, allStores] as const,
}

export const reportsApi = {
  dashboard(from: string, to: string, allStores: boolean) {
    return apiClient
      .get<Dashboard>('/dashboard', { params: compactParams({ from, to, allStores }) })
      .then((r) => r.data)
  },
  table(kind: ReportKind, from: string, to: string, allStores: boolean) {
    return apiClient
      .get<ReportTable>('/reports', { params: compactParams({ kind, from, to, allStores }) })
      .then((r) => r.data)
  },
  async export(kind: ReportKind, from: string, to: string, allStores: boolean, format: string) {
    const response = await apiClient.get<Blob>('/reports/export', {
      params: compactParams({ kind, from, to, allStores, format }),
      responseType: 'blob',
    })
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a')
    link.href = url
    link.download = `relatorio-${kind.toLowerCase()}.${format}`
    link.click()
    URL.revokeObjectURL(url)
  },
}
