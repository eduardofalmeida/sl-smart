import { apiClient } from '@/lib/api/client'

/** Resumo do fechamento do dia por WhatsApp (D-128). */
export type DailySummaryModel = 'FINANCIAL' | 'STOCK' | 'OPERATIONS'

export const DAILY_SUMMARY_MODELS: DailySummaryModel[] = ['FINANCIAL', 'STOCK', 'OPERATIONS']

export interface DailySummaryRecipient {
  id: string
  name: string
  phone: string
  models: DailySummaryModel[]
  active: boolean
  consentAt: string
  version: number
}

export interface DailySummaryRecipientPayload {
  name: string
  phone: string
  models: DailySummaryModel[]
  active: boolean
  consent?: boolean
}

export interface DailySummaryPreview {
  date: string
  from: string
  to: string
  messages: Array<{ model: DailySummaryModel; title: string; text: string }>
}

export interface DailySummaryDispatch {
  id: string
  date: string
  model: DailySummaryModel
  destination: string
  trigger: 'AUTO' | 'MANUAL'
  notificationId?: string
  createdAt: string
}

export const dailySummaryKeys = {
  all: ['daily-summary'] as const,
  recipients: ['daily-summary', 'recipients'] as const,
  preview: (date: string) => ['daily-summary', 'preview', date] as const,
  dispatches: ['daily-summary', 'dispatches'] as const,
}

export const dailySummaryApi = {
  recipients(): Promise<DailySummaryRecipient[]> {
    return apiClient.get<DailySummaryRecipient[]>('/daily-summary/recipients').then((r) => r.data)
  },
  createRecipient(payload: DailySummaryRecipientPayload): Promise<DailySummaryRecipient> {
    return apiClient.post<DailySummaryRecipient>('/daily-summary/recipients', payload).then((r) => r.data)
  },
  updateRecipient(id: string, payload: DailySummaryRecipientPayload): Promise<DailySummaryRecipient> {
    return apiClient.put<DailySummaryRecipient>(`/daily-summary/recipients/${id}`, payload).then((r) => r.data)
  },
  deleteRecipient(id: string): Promise<void> {
    return apiClient.delete(`/daily-summary/recipients/${id}`).then(() => undefined)
  },
  preview(date?: string): Promise<DailySummaryPreview> {
    return apiClient
      .get<DailySummaryPreview>('/daily-summary/preview', { params: date ? { date } : undefined })
      .then((r) => r.data)
  },
  send(date?: string): Promise<{ date: string; messages: number; recipients: string[] }> {
    return apiClient.post('/daily-summary/send', { date: date || undefined }).then((r) => r.data)
  },
  dispatches(): Promise<DailySummaryDispatch[]> {
    return apiClient.get<DailySummaryDispatch[]>('/daily-summary/dispatches').then((r) => r.data)
  },
}
