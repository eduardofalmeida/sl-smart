import type { Address } from '@/features/stores/api/stores-api'
import { apiClient } from '@/lib/api/client'

export interface Company {
  id: string
  legalName: string
  tradeName: string
  document: string
  email?: string
  phone?: string
  address?: Address
  timezone: string
  locale: string
  currency: string
  status: 'ACTIVE' | 'SUSPENDED'
  createdAt: string
  updatedAt: string
  version: number
}

export interface CompanyUpdatePayload {
  legalName: string
  tradeName: string
  email?: string
  phone?: string
  address?: Address
  timezone: string
  version: number
}

export interface LoyaltySettings {
  enabled: boolean
  reaisPerPoint: number
  version: number
}

export const companyKeys = {
  current: ['company'] as const,
  secrets: ['company', 'webhook-secrets'] as const,
  loyalty: ['company', 'loyalty'] as const,
}

export const companyApi = {
  async get(): Promise<Company> {
    const { data } = await apiClient.get<Company>('/company')
    return data
  },
  async update(payload: CompanyUpdatePayload): Promise<Company> {
    const { data } = await apiClient.put<Company>('/company', payload)
    return data
  },
  async loyalty(): Promise<LoyaltySettings> {
    const { data } = await apiClient.get<LoyaltySettings>('/company/loyalty')
    return data
  },
  async updateLoyalty(payload: LoyaltySettings): Promise<LoyaltySettings> {
    const { data } = await apiClient.put<LoyaltySettings>('/company/loyalty', payload)
    return data
  },
  async webhookSecrets(): Promise<{ payment: string; billing: string; marketplace: string }> {
    const { data } = await apiClient.get<{ payment: string; billing: string; marketplace: string }>('/company/webhook-secrets')
    return data
  },
}
