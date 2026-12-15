import { AnimatePresence, m } from 'framer-motion'
import { useTranslation } from 'react-i18next'
import { Outlet, useLocation } from 'react-router-dom'
import { AppBreadcrumb } from './breadcrumb'
import { CommandPalette } from './command-palette'
import { MobileBottomNav, MobileNavDrawer } from './mobile-nav'
import { Sidebar } from './sidebar'
import { Topbar } from './topbar'
import { isOperationalPath } from '@/lib/operational-path'
import { useCommandPaletteShortcut } from './use-command-palette-shortcut'

export function AppLayout() {
  const { t } = useTranslation()
  const location = useLocation()
  const operational = isOperationalPath(location.pathname)
  useCommandPaletteShortcut()

  return (
    <div className="flex min-h-dvh">
      <a
        href="#conteudo"
        className="sr-only z-50 rounded-md bg-primary px-3 py-2 text-primary-foreground focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        {t('nav.skipToContent')}
      </a>
      <Sidebar />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar />
        <main id="conteudo" className={operational ? 'flex min-h-0 flex-1 flex-col p-3 lg:p-4' : 'flex-1 px-4 py-6 pb-24 lg:px-8 lg:pb-8'}>
          <AnimatePresence mode="wait" initial={false}>
            <m.div
              key={location.pathname}
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.18, ease: 'easeOut' }}
              className={operational ? 'flex min-h-0 w-full flex-1 flex-col' : 'mx-auto flex w-full max-w-7xl flex-col gap-4'}
            >
              {operational ? null : <AppBreadcrumb />}
              <Outlet />
            </m.div>
          </AnimatePresence>
        </main>
      </div>
      {operational ? null : <MobileBottomNav />}
      <MobileNavDrawer />
      <CommandPalette />
    </div>
  )
}
