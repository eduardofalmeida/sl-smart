import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

/**
 * Estado da sessão no cliente.
 *
 * - O access token fica SOMENTE em memória (nunca em localStorage), reduzindo o impacto de XSS.
 * - O refresh token é responsabilidade do servidor, em cookie httpOnly; o cliente apenas sabe
 *   se existe uma sessão a ser renovada (`hasSession`).
 * - `activeStoreId` é a loja ativa enviada no header X-Store-Id; o backend valida o acesso.
 */
interface SessionState {
  accessToken: string | null
  hasSession: boolean
  activeStoreId: string | null
  startSession: (accessToken: string) => void
  setAccessToken: (accessToken: string) => void
  setActiveStore: (storeId: string | null) => void
  clearSession: () => void
}

export const useSessionStore = create<SessionState>()(
  persist(
    (set) => ({
      accessToken: null,
      hasSession: false,
      activeStoreId: null,
      startSession: (accessToken) => set({ accessToken, hasSession: true }),
      setAccessToken: (accessToken) => set({ accessToken }),
      setActiveStore: (activeStoreId) => set({ activeStoreId }),
      clearSession: () => set({ accessToken: null, hasSession: false, activeStoreId: null }),
    }),
    {
      name: 'slsmart-session',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({ hasSession: state.hasSession, activeStoreId: state.activeStoreId }),
    },
  ),
)
