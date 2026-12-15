import { apiClient } from '@/lib/api/client'

export interface SystemStatus {
  application: string
  version: string
  serverTime: string
}

export interface SystemStatusResult extends SystemStatus {
  /** Tempo de resposta medido no cliente, em milissegundos. */
  latencyMs: number
}

export async function fetchSystemStatus(): Promise<SystemStatusResult> {
  const startedAt = performance.now()
  const { data } = await apiClient.get<SystemStatus>('/public/system/status')
  return { ...data, latencyMs: Math.round(performance.now() - startedAt) }
}
