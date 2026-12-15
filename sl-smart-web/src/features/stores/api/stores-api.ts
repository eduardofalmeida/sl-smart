import type { StoreType } from '@/features/auth/types'
import { apiClient } from '@/lib/api/client'

export interface Address {
  street?: string
  number?: string
  complement?: string
  district?: string
  city?: string
  state?: string
  zipCode?: string
}

export interface Store {
  id: string
  name: string
  slug: string
  type: StoreType
  document?: string
  email?: string
  phone?: string
  whatsapp?: string
  address?: Address
  timezone: string
  primaryColor?: string
  active: boolean
  createdAt: string
  updatedAt: string
  version: number
  logoUrl?: string
  logoThumbnailUrl?: string
}

export interface StorePayload {
  name: string
  slug?: string
  type: StoreType
  document?: string
  email?: string
  phone?: string
  whatsapp?: string
  address?: Address
  timezone?: string
  primaryColor?: string
  version?: number
}

export const storeKeys = {
  all: ['stores'] as const,
}

export const storesApi = {
  async list(): Promise<Store[]> {
    const { data } = await apiClient.get<Store[]>('/stores')
    return data
  },
  async create(payload: StorePayload): Promise<Store> {
    const { data } = await apiClient.post<Store>('/stores', payload)
    return data
  },
  async update(id: string, payload: StorePayload): Promise<Store> {
    const { data } = await apiClient.put<Store>(`/stores/${id}`, payload)
    return data
  },
  async activate(id: string): Promise<Store> {
    const { data } = await apiClient.post<Store>(`/stores/${id}/activate`)
    return data
  },
  async deactivate(id: string): Promise<Store> {
    const { data } = await apiClient.post<Store>(`/stores/${id}/deactivate`)
    return data
  },
  async uploadLogo(id: string, file: File): Promise<Store> {
    const body = new FormData()
    body.append('file', file)
    const { data } = await apiClient.post<Store>(`/stores/${id}/logo`, body)
    return data
  },
  async removeLogo(id: string): Promise<Store> {
    const { data } = await apiClient.delete<Store>(`/stores/${id}/logo`)
    return data
  },
}
