import type { StoreType } from '@/features/auth/types'
import type { Company, CompanyUpdatePayload } from '@/features/company/api/company-api'
import type { SubscriptionStatus } from '@/features/platform/api/billing-api'
import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export interface OnboardingPayload {
  company: {
    legalName: string
    tradeName: string
    document: string
    email?: string
    phone?: string
    timezone: string
  }
  store: { name: string; type: StoreType }
  owner: { fullName: string; email: string; phone?: string; password: string }
}

export interface OnboardingResult {
  company: Company
  storeId: string
  ownerId: string
}

export interface PlatformStoreSummary {
  id: string
  name: string
  type: StoreType
  active: boolean
  createdAt: string
}

export interface PlatformUserSummary {
  id: string
  fullName: string
  email: string
  status: 'ACTIVE' | 'INACTIVE'
  roles: string[]
  lastLoginAt?: string
}

export interface PlatformUsage {
  activeStores: number
  maxStores: number | null
  activeUsers: number
  maxUsers: number | null
  subscriptionStatus: SubscriptionStatus | null
}

export interface PlatformAuditEntry {
  id: string
  createdAt: string
  action: string
  actorType: string
  actorEmail?: string
  entityType?: string
  entityId?: string
  tenantId?: string
  tenantName?: string
  reason?: string
}

export interface PlatformAdmin {
  id: string
  fullName: string
  email: string
  active: boolean
  mustChangePassword: boolean
  locked: boolean
  lastLoginAt?: string
  createdAt: string
}

export interface PlatformAdminCreatePayload {
  fullName: string
  email: string
  password: string
}

export const platformKeys = {
  tenants: (search: string, page: PageParams) => ['platform', 'tenants', search, page] as const,
  tenant: (id: string) => ['platform', 'tenant', id] as const,
  stores: (id: string) => ['platform', 'tenant', id, 'stores'] as const,
  users: (id: string) => ['platform', 'tenant', id, 'users'] as const,
  usage: (id: string) => ['platform', 'tenant', id, 'usage'] as const,
  history: (id: string, page: PageParams) => ['platform', 'tenant', id, 'history', page] as const,
  audit: (page: PageParams) => ['platform', 'audit', page] as const,
  admins: ['platform', 'admins'] as const,
  all: ['platform'] as const,
}

export const platformApi = {
  async tenants(search: string, page: PageParams): Promise<Page<Company>> {
    const { data } = await apiClient.get<Page<Company>>('/platform/tenants', {
      params: compactParams({ search: search.trim(), page: page.page, size: page.size, sort: page.sort }),
    })
    return data
  },
  async tenant(id: string): Promise<Company> {
    const { data } = await apiClient.get<Company>(`/platform/tenants/${id}`)
    return data
  },
  async onboard(payload: OnboardingPayload): Promise<OnboardingResult> {
    const { data } = await apiClient.post<OnboardingResult>('/platform/tenants', payload)
    return data
  },
  async updateTenant(id: string, payload: CompanyUpdatePayload): Promise<Company> {
    const { data } = await apiClient.put<Company>(`/platform/tenants/${id}`, payload)
    return data
  },
  async stores(id: string): Promise<PlatformStoreSummary[]> {
    const { data } = await apiClient.get<PlatformStoreSummary[]>(`/platform/tenants/${id}/stores`)
    return data
  },
  async users(id: string): Promise<PlatformUserSummary[]> {
    const { data } = await apiClient.get<PlatformUserSummary[]>(`/platform/tenants/${id}/users`)
    return data
  },
  async usage(id: string): Promise<PlatformUsage> {
    const { data } = await apiClient.get<PlatformUsage>(`/platform/tenants/${id}/usage`)
    return data
  },
  async history(id: string, page: PageParams): Promise<Page<PlatformAuditEntry>> {
    const { data } = await apiClient.get<Page<PlatformAuditEntry>>(`/platform/tenants/${id}/history`, {
      params: compactParams({ page: page.page, size: page.size, sort: page.sort }),
    })
    return data
  },
  async audit(page: PageParams): Promise<Page<PlatformAuditEntry>> {
    const { data } = await apiClient.get<Page<PlatformAuditEntry>>('/platform/audit-logs', {
      params: compactParams({ page: page.page, size: page.size, sort: page.sort }),
    })
    return data
  },
  async admins(): Promise<PlatformAdmin[]> {
    const { data } = await apiClient.get<PlatformAdmin[]>('/platform/admins')
    return data
  },
  async createAdmin(payload: PlatformAdminCreatePayload): Promise<PlatformAdmin> {
    const { data } = await apiClient.post<PlatformAdmin>('/platform/admins', payload)
    return data
  },
  async deactivateAdmin(id: string): Promise<PlatformAdmin> {
    const { data } = await apiClient.post<PlatformAdmin>(`/platform/admins/${id}/deactivate`)
    return data
  },
  async activateAdmin(id: string): Promise<PlatformAdmin> {
    const { data } = await apiClient.post<PlatformAdmin>(`/platform/admins/${id}/activate`)
    return data
  },
}
