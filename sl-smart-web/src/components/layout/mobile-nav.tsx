import { Menu } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { NavLink } from 'react-router-dom'
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { cn } from '@/lib/utils'
import { mobilePrimaryItems } from '@/navigation/nav-items'
import { useNavItems } from '@/navigation/use-nav-items'
import { useUiStore } from '@/stores/ui-store'
import { BrandMark } from './brand-mark'
import { NavGroups } from './sidebar'
import { CompanyName } from './session-context'

/** Drawer com a navegação completa (mobile). */
export function MobileNavDrawer() {
  const { t } = useTranslation()
  const open = useUiStore((state) => state.mobileNavOpen)
  const setOpen = useUiStore((state) => state.setMobileNavOpen)
  return (
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetContent side="left" className="bg-sidebar p-0" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle asChild>
            <div className="flex flex-col items-start gap-1">
              <BrandMark />
              <CompanyName className="truncate text-sm text-muted-foreground" />
            </div>
          </SheetTitle>
          <SheetDescription className="sr-only">{t('nav.mainNavigation')}</SheetDescription>
        </SheetHeader>
        <nav aria-label={t('nav.mainNavigation')} className="px-3">
          <NavGroups onNavigate={() => setOpen(false)} />
        </nav>
      </SheetContent>
    </Sheet>
  )
}

/** Barra inferior com os destinos principais e acesso ao menu completo (mobile). */
export function MobileBottomNav() {
  const { t } = useTranslation()
  const setOpen = useUiStore((state) => state.setMobileNavOpen)
  const primary = mobilePrimaryItems(useNavItems())

  const itemClass = 'flex flex-1 flex-col items-center justify-center gap-1 py-2 text-[11px] font-medium'

  return (
    <nav
      aria-label={t('nav.quickNavigation')}
      className="fixed inset-x-0 bottom-0 z-40 flex border-t bg-card/95 pb-[env(safe-area-inset-bottom)] backdrop-blur lg:hidden"
    >
      {primary.map((item) => {
        const Icon = item.icon
        return (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.to === '/'}
            className={({ isActive }) =>
              cn(itemClass, isActive ? 'font-semibold text-foreground shadow-[inset_0_-2px_0_0_var(--brand-indicator)]' : 'text-muted-foreground')
            }
          >
            <Icon className="size-5" aria-hidden="true" />
            {t(item.labelKey)}
          </NavLink>
        )
      })}
      <button type="button" onClick={() => setOpen(true)} className={cn(itemClass, 'text-muted-foreground')}>
        <Menu className="size-5" aria-hidden="true" />
        {t('nav.menu')}
      </button>
    </nav>
  )
}
