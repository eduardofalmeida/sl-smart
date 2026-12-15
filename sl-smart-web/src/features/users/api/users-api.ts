import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export type UserStatus = 'ACTIVE' | 'INACTIVE'
export type PermissionEffect = 'GRANT' | 'REVOKE'

export interface User {
  id: string
  email: string
  fullName: string
  phone?: string
  status: UserStatus
  roles: string[]
  storeIds: string[]
  permissionOverrides: Record<string, PermissionEffect>
  effectivePermissions: string[]
  mustChangePassword: boolean
  locked: boolean
  lastLoginAt?: string
  createdAt: string
  updatedAt: string
  version: number
  maxDiscountPercent?: string | number | null
  hasOperationPin?: boolean
}

export interface UserFilters {
  search?: string
  status?: UserStatus
  role?: string
}

export interface UserPayload {
  fullName: string
  phone?: string
  roles: string[]
  storeIds: string[]
  permissionOverrides: Record<string, PermissionEffect>
  maxDiscountPercent?: string
  operationPin?: string
}

export interface UserCreatePayload extends UserPayload {
  email: string
  password: string
}

export interface UserUpdatePayload extends UserPayload {
  version: number
}

export interface Role {
  code: string
  name: string
  description: string
  permissions: string[]
}

export interface PermissionDefinition {
  code: string
  module: string
  name: string
  description: string
}

export const userKeys = {
  all: ['users'] as const,
  list: (filters: UserFilters, page: PageParams) => ['users', 'list', filters, page] as const,
  roles: ['access', 'roles'] as const,
  permissions: ['access', 'permissions'] as const,
}

export const usersApi = {
  async list(filters: UserFilters, page: PageParams): Promise<Page<User>> {
    const { data } = await apiClient.get<Page<User>>('/users', {
      params: compactParams({ ...filters, page: page.page, size: page.size, sort: page.sort }),
    })
    return data
  },
  async create(payload: UserCreatePayload): Promise<User> {
    const { data } = await apiClient.post<User>('/users', payload)
    return data
  },
  async update(id: string, payload: UserUpdatePayload): Promise<User> {
    const { data } = await apiClient.put<User>(`/users/${id}`, payload)
    return data
  },
  async activate(id: string): Promise<User> {
    const { data } = await apiClient.post<User>(`/users/${id}/activate`)
    return data
  },
  async deactivate(id: string): Promise<User> {
    const { data } = await apiClient.post<User>(`/users/${id}/deactivate`)
    return data
  },
  async resetPassword(id: string, newPassword: string): Promise<User> {
    const { data } = await apiClient.post<User>(`/users/${id}/reset-password`, { newPassword })
    return data
  },
  async roles(): Promise<Role[]> {
    const { data } = await apiClient.get<Role[]>('/access/roles')
    return data
  },
  async permissions(): Promise<PermissionDefinition[]> {
    const { data } = await apiClient.get<PermissionDefinition[]>('/access/permissions')
    return data
  },
}
