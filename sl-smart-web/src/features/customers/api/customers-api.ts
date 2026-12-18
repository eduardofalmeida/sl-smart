import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'
import type { Address } from '@/features/stores/api/stores-api'

export interface Customer {
  id: string
  name: string
  document?: string
  email?: string
  phone?: string
  notes?: string
  creditLimit?: string
  creditBalance?: string
  creditAvailable?: string
  loyaltyPoints?: number
  marketingConsent?: boolean
  consentAt?: string
  active: boolean
  lastPurchaseAt?: string
  averageTicket?: string
  purchaseCount?: number
  phoneHint?: string
  addresses?: CustomerAddress[]
  createdAt?: string
  updatedAt?: string
  version?: number
}

export interface CustomerAddress {
  id: string
  label: string
  defaultAddress: boolean
  address?: Address
  version: number
}

export interface CustomerPayload {
  name: string
  document?: string
  email?: string
  phone?: string
  notes?: string
  creditLimit?: string
  marketingConsent?: boolean
  version?: number
}

/** Cadastro rápido do balcão e da comanda (D-121). */
export interface QuickCustomerPayload {
  name: string
  phone: string
  document?: string
}

export interface Campaign {
  id: string
  title: string
  body: string
  status: 'DRAFT' | 'SENT'
  sentAt?: string
  recipientCount: number
  createdAt: string
  version: number
}

export const customerKeys = {
  list: (search: string, page: PageParams) => ['customers', search, page] as const,
  campaigns: (page: PageParams) => ['campaigns', page] as const,
}

export const customersApi = {
  list(search: string, page: PageParams) {
    return apiClient
      .get<Page<Customer>>('/customers', { params: compactParams({ search, ...page }) })
      .then((r) => r.data)
  },
  create(payload: CustomerPayload) {
    return apiClient.post<Customer>('/customers', payload).then((r) => r.data)
  },
  quickCreate(payload: QuickCustomerPayload) {
    return apiClient.post<Customer>('/customers/quick', payload).then((r) => r.data)
  },
  update(id: string, payload: CustomerPayload) {
    return apiClient.put<Customer>(`/customers/${id}`, payload).then((r) => r.data)
  },
  activate(id: string) {
    return apiClient.post<Customer>(`/customers/${id}/activate`).then((r) => r.data)
  },
  deactivate(id: string) {
    return apiClient.post<Customer>(`/customers/${id}/deactivate`).then((r) => r.data)
  },
  export(id: string) {
    return apiClient.get<Customer>(`/customers/${id}/export`).then((r) => r.data)
  },
  anonymize(id: string) {
    return apiClient.post<Customer>(`/customers/${id}/anonymize`).then((r) => r.data)
  },
  listCampaigns(page: PageParams) {
    return apiClient.get<Page<Campaign>>('/campaigns', { params: compactParams({ ...page }) }).then((r) => r.data)
  },
  createCampaign(payload: { title: string; body: string }) {
    return apiClient.post<Campaign>('/campaigns', payload).then((r) => r.data)
  },
  sendCampaign(id: string) {
    return apiClient.post<Campaign>(`/campaigns/${id}/send`).then((r) => r.data)
  },
}
