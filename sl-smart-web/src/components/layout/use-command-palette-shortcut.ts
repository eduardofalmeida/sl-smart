import { useEffect } from 'react'
import { useUiStore } from '@/stores/ui-store'

/** Registra o atalho global Ctrl/Cmd + K para abrir/fechar a busca. */
export function useCommandPaletteShortcut() {
  const setOpen = useUiStore((state) => state.setCommandPaletteOpen)

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setOpen(!useUiStore.getState().commandPaletteOpen)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [setOpen])
}
