import { useEffect } from 'react'
import { useUiStore } from '@/stores/ui-store'
import { DARK_MEDIA_QUERY, resolveIsDark } from './theme'

/** Mantém a classe `dark` do <html> sincronizada com a preferência do usuário e do sistema. */
export function ThemeSync() {
  const theme = useUiStore((state) => state.theme)

  useEffect(() => {
    const media = window.matchMedia(DARK_MEDIA_QUERY)
    const apply = () => {
      document.documentElement.classList.toggle('dark', resolveIsDark(theme, media.matches))
    }
    apply()
    media.addEventListener('change', apply)
    return () => media.removeEventListener('change', apply)
  }, [theme])

  return null
}
