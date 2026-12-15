import { Menu, Search } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useLocation } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { DeliveryMenuControls } from '@/features/delivery/components/delivery-menu-controls'
import { UserMenu } from '@/features/auth/components/user-menu'
import { ApiStatusIndicator } from '@/features/system/components/api-status-indicator'
import { isOperationalPath } from '@/lib/operational-path'
import { useUiStore } from '@/stores/ui-store'
import { SessionContext } from './session-context'
import { ThemeToggle } from './theme-toggle'

const isMac = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform)

export function Topbar() {
  const { t } = useTranslation()
  const location = useLocation()
  const operational = isOperationalPath(location.pathname)
  const onDeliveryBoard = location.pathname === '/delivery'
  const setCommandPaletteOpen = useUiStore((state) => state.setCommandPaletteOpen)
  const setMobileNavOpen = useUiStore((state) => state.setMobileNavOpen)

  return (
    <header className="sticky top-0 z-30 grid h-16 grid-cols-[minmax(0,1fr)_auto_auto] items-center gap-2 border-b bg-background/85 px-3 backdrop-blur lg:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] lg:gap-3 lg:px-6">
      <div className="flex min-w-0 items-center gap-2">
        <Button
          variant="ghost"
          size="icon"
          className="size-11 shrink-0 lg:hidden"
          onClick={() => setMobileNavOpen(true)}
          aria-label={t('nav.openMenu')}
        >
          <Menu aria-hidden="true" />
        </Button>
        <SessionContext />
        {onDeliveryBoard ? null : <DeliveryMenuControls variant="chip" />}
      </div>

      <button
        type="button"
        onClick={() => setCommandPaletteOpen(true)}
        className="flex h-11 w-11 items-center justify-center rounded-md border bg-card text-sm text-muted-foreground transition-colors hover:bg-accent lg:h-10 lg:w-[min(420px,36vw)] lg:justify-start lg:gap-2 lg:px-3"
        aria-label={t('commandPalette.title')}
        aria-keyshortcuts={isMac ? 'Meta+K' : 'Control+K'}
      >
        <Search className="size-4 shrink-0" aria-hidden="true" />
        <span className="hidden flex-1 truncate text-left lg:inline">{t('commandPalette.trigger')}</span>
        <kbd className="hidden rounded border bg-muted px-1.5 py-0.5 text-[10px] font-medium lg:inline">
          {isMac ? '⌘' : 'Ctrl'} K
        </kbd>
      </button>

      <div className="flex items-center justify-end gap-2">
        {operational ? null : <ApiStatusIndicator className="hidden lg:inline-flex" />}
        {operational ? null : <ThemeToggle />}
        <UserMenu />
      </div>
    </header>
  )
}
