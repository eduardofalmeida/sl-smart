import { apiClient } from '@/lib/api/client'
import { revokeSession } from '@/lib/api/session-refresh'
import type { AuthTokenResponse, CurrentUser } from '../types'

export const authKeys = {
  me: ['auth', 'me'] as const,
}

export const authApi = {
  async login(email: string, password: string): Promise<AuthTokenResponse> {
    const { data } = await apiClient.post<AuthTokenResponse>(
      '/auth/login',
      { email, password },
      { skipAuthRefresh: true, skipAuthHeader: true, skipStoreHeader: true },
    )
    return data
  },

  async me(): Promise<CurrentUser> {
    const { data } = await apiClient.get<CurrentUser>('/auth/me', { skipStoreHeader: true })
    return data
  },

  async changePassword(currentPassword: string, newPassword: string): Promise<AuthTokenResponse> {
    const { data } = await apiClient.post<AuthTokenResponse>(
      '/auth/change-password',
      { currentPassword, newPassword },
      { skipStoreHeader: true },
    )
    return data
  },

  logout: revokeSession,
}
