import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export type FiscalKind = 'NFCE' | 'SAT' | 'NFE'
export type FiscalStatus = 'ISSUED' | 'CANCELLED' | 'REJECTED' | 'UNUSED'

export interface FiscalDocument {
  id: string
  saleId?: string
  kind: FiscalKind
  status: FiscalStatus
  number: number
  series: number
  accessKey?: string
  protocol?: string
  xml?: string
  mock: boolean
  valid: boolean
  cancelReason?: string
  createdAt: string
  updatedAt: string
  version: number
}

export const fiscalKeys = {
  provider: ['fiscal', 'provider'] as const,
  list: (page: PageParams) => ['fiscal', 'documents', page] as const,
}

export const fiscalApi = {
  provider() {
    return apiClient
      .get<{
        provider: string
        mock: boolean
        homologated: boolean
        certificateConfigured: boolean
        message: string
      }>('/fiscal/provider')
      .then((r) => r.data)
  },
  list(page: PageParams) {
    return apiClient.get<Page<FiscalDocument>>('/fiscal/documents', { params: compactParams({ ...page }) }).then((r) => r.data)
  },
  get(id: string) {
    return apiClient.get<FiscalDocument>(`/fiscal/documents/${id}`).then((r) => r.data)
  },
  issue(payload: { saleId: string; kind: FiscalKind }) {
    return apiClient.post<FiscalDocument>('/fiscal/documents', payload).then((r) => r.data)
  },
  cancel(id: string, reason: string) {
    return apiClient.post<FiscalDocument>(`/fiscal/documents/${id}/cancel`, { reason }).then((r) => r.data)
  },
  unused(payload: { kind: FiscalKind; number: number; series: number }) {
    return apiClient.post<FiscalDocument>('/fiscal/documents/unused', payload).then((r) => r.data)
  },
  async pdf(id: string) {
    const response = await apiClient.get<Blob>(`/fiscal/documents/${id}/pdf`, { responseType: 'blob' })
    return response.data
  },
}
