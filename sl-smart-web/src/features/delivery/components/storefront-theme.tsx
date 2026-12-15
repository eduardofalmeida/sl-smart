import { useEffect } from 'react'
import { DARK_MEDIA_QUERY, resolveIsDark } from '@/components/theme/theme'
import { useUiStore } from '@/stores/ui-store'

export type StorefrontTheme = 'LIGHT' | 'DARK'

/** Aplica o tema da loja na página pública e devolve o tema da conta ao sair. */
export function StorefrontThemeScope({ theme }: { theme?: StorefrontTheme }) {
  useEffect(() => {
    if (!theme) return
    document.documentElement.classList.toggle('dark', theme === 'DARK')
    return () => {
      const preference = useUiStore.getState().theme
      const system = window.matchMedia(DARK_MEDIA_QUERY).matches
      document.documentElement.classList.toggle('dark', resolveIsDark(preference, system))
    }
  }, [theme])
  return null
}
