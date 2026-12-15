import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'

export type ThemePreference = 'light' | 'dark' | 'system'

interface UiState {
  theme: ThemePreference
  sidebarCollapsed: boolean
  /** Quando verdadeiro, a escolha de recolher ou abrir vale em qualquer largura. */
  sidebarPinned: boolean
  /** Grupos da lateral abertos pelo usuário, além do grupo da rota atual. */
  openNavGroups: string[]
  commandPaletteOpen: boolean
  mobileNavOpen: boolean
  setTheme: (theme: ThemePreference) => void
  toggleSidebar: () => void
  toggleNavGroup: (id: string) => void
  setCommandPaletteOpen: (open: boolean) => void
  setMobileNavOpen: (open: boolean) => void
}

function sidebarIsCompactRange() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(min-width: 1024px) and (max-width: 1279.98px)').matches
}

/** Chave usada também pelo script anti-flash em index.html. */
export const UI_STORAGE_KEY = 'slsmart-ui'

export const useUiStore = create<UiState>()(
  persist(
    (set) => ({
      theme: 'system',
      sidebarCollapsed: false,
      sidebarPinned: false,
      openNavGroups: [],
      commandPaletteOpen: false,
      mobileNavOpen: false,
      setTheme: (theme) => set({ theme }),
      toggleSidebar: () =>
        set((state) => {
          const effective = state.sidebarPinned ? state.sidebarCollapsed : sidebarIsCompactRange() || state.sidebarCollapsed
          return { sidebarCollapsed: !effective, sidebarPinned: true }
        }),
      toggleNavGroup: (id) =>
        set((state) => {
          const open = state.openNavGroups ?? []
          return {
            openNavGroups: open.includes(id) ? open.filter((group) => group !== id) : [...open, id],
          }
        }),
      setCommandPaletteOpen: (commandPaletteOpen) => set({ commandPaletteOpen }),
      setMobileNavOpen: (mobileNavOpen) => set({ mobileNavOpen }),
    }),
    {
      name: UI_STORAGE_KEY,
      version: 2,
      storage: createJSONStorage(() => localStorage),
      migrate: (persisted, version) => {
        const state = persisted as Partial<UiState>
        if (version < 2) return { ...state, sidebarPinned: state.sidebarCollapsed === true }
        return state
      },
      partialize: (state) => ({
        theme: state.theme,
        sidebarCollapsed: state.sidebarCollapsed,
        sidebarPinned: state.sidebarPinned,
        openNavGroups: state.openNavGroups,
      }),
    },
  ),
)
