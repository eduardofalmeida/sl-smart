import { ChevronRight, PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { Popover as PopoverPrimitive } from 'radix-ui'
import * as React from 'react'
import { useTranslation } from 'react-i18next'
import { NavLink, useLocation } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { SimpleTooltip } from '@/components/ui/tooltip'
import { cn } from '@/lib/utils'
import { bestNavMatch, groupNavItems, NAV_GROUPS, navItemMatches, navLinkIsExact, type NavGroupId, type NavItem } from '@/navigation/nav-items'
import { useNavItems } from '@/navigation/use-nav-items'
import { useMediaQuery } from '@/lib/use-media-query'
import { useUiStore } from '@/stores/ui-store'
import { BrandMark } from './brand-mark'

export function NavItemLink({
  item,
  items,
  collapsed = false,
  onNavigate,
}: {
  item: NavItem
  items: NavItem[]
  collapsed?: boolean
  onNavigate?: () => void
}) {
  const { t } = useTranslation()
  const Icon = item.icon
  const label = t(item.labelKey)

  const link = (
    <NavLink
      to={item.to}
      end={navLinkIsExact(item, items)}
      onClick={onNavigate}
      aria-label={collapsed ? label : undefined}
      className={({ isActive }) =>
        cn(
          'group flex h-10 items-center gap-3 rounded-lg px-3 text-sm font-medium text-sidebar-foreground transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground',
          isActive && 'bg-sidebar-accent font-semibold text-sidebar-accent-foreground shadow-[inset_3px_0_0_0_var(--brand-indicator)]',
          collapsed && 'justify-center px-2',
        )
      }
    >
      <Icon className="size-[18px] shrink-0" aria-hidden="true" />
      {!collapsed && <span className="truncate">{label}</span>}
    </NavLink>
  )

  return collapsed ? (
    <SimpleTooltip content={label} side="right">
      {link}
    </SimpleTooltip>
  ) : (
    link
  )
}

function routeGroup(items: NavItem[], pathname: string): NavGroupId | null {
  const match = bestNavMatch(
    pathname,
    items.filter((item) => item.group && item.group !== 'operation' && item.sidebar !== false),
  )
  return match?.group ?? null
}

function GroupLabel({ children }: { children: React.ReactNode }) {
  return <h2 className="px-3 pb-1 text-[11px] font-medium tracking-wider text-muted-foreground uppercase">{children}</h2>
}

export function NavGroups({
  collapsed = false,
  onNavigate,
}: {
  collapsed?: boolean
  onNavigate?: () => void
}) {
  const { t } = useTranslation()
  const location = useLocation()
  const items = useNavItems()
  const groups = groupNavItems(items)
  const current = routeGroup(items, location.pathname)
  const storedOpen = useUiStore((state) => state.openNavGroups) ?? []
  const toggleNavGroup = useUiStore((state) => state.toggleNavGroup)
  const [dismissed, setDismissed] = React.useState<string | null>(null)
  const [flyout, setFlyout] = React.useState<NavGroupId | null>(null)

  const isOpen = (id: NavGroupId) => {
    if (dismissed === `${location.pathname}:${id}`) return storedOpen.includes(id)
    if (current === id) return true
    return storedOpen.includes(id)
  }

  const toggle = (id: NavGroupId) => {
    if (isOpen(id)) {
      setDismissed(`${location.pathname}:${id}`)
      if (storedOpen.includes(id)) toggleNavGroup(id)
      return
    }
    setDismissed(null)
    if (!storedOpen.includes(id)) toggleNavGroup(id)
  }

  const closeFlyout = () => {
    setFlyout(null)
    onNavigate?.()
  }

  return (
    <div className="flex flex-col gap-4">
      {groups.map((group) => {
        const meta = NAV_GROUPS[group.id]
        const label = t(meta.labelKey)
        const Icon = meta.icon
        if (group.id === 'operation') {
          return (
            <section key={group.id} aria-label={label} className="flex flex-col gap-1">
              {!collapsed && <GroupLabel>{label}</GroupLabel>}
              <ul className="flex flex-col gap-1">
                {group.items.map((item) => (
                  <li key={item.to}>
                    <NavItemLink item={item} items={items} collapsed={collapsed} onNavigate={onNavigate} />
                  </li>
                ))}
              </ul>
            </section>
          )
        }

        if (collapsed) {
          const childActive = group.items.some((item) => navItemMatches(location.pathname, item))
          return (
            <PopoverPrimitive.Root
              key={group.id}
              open={flyout === group.id}
              onOpenChange={(open) => setFlyout(open ? group.id : null)}
            >
              <PopoverPrimitive.Trigger asChild>
                <button
                  type="button"
                  aria-label={label}
                  aria-expanded={flyout === group.id}
                  aria-haspopup="dialog"
                  className={cn(
                    'flex h-10 w-full items-center justify-center rounded-lg text-sidebar-foreground hover:bg-sidebar-accent hover:text-sidebar-accent-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-sidebar focus-visible:outline-none',
                    childActive && 'bg-sidebar-accent text-sidebar-accent-foreground shadow-[inset_3px_0_0_0_var(--brand-indicator)]',
                  )}
                >
                  <Icon className="size-[18px] shrink-0" aria-hidden="true" />
                </button>
              </PopoverPrimitive.Trigger>
              <PopoverPrimitive.Portal>
                <PopoverPrimitive.Content
                  side="right"
                  align="start"
                  sideOffset={8}
                  className="z-50 w-56 rounded-lg border bg-popover p-1 text-popover-foreground shadow-overlay outline-none"
                >
                  <p className="px-3 py-1.5 text-[11px] font-medium tracking-wider text-muted-foreground uppercase">{label}</p>
                  <ul className="flex flex-col gap-1">
                    {group.items.map((item) => (
                      <li key={item.to}>
                        <NavItemLink item={item} items={items} onNavigate={closeFlyout} />
                      </li>
                    ))}
                  </ul>
                </PopoverPrimitive.Content>
              </PopoverPrimitive.Portal>
            </PopoverPrimitive.Root>
          )
        }

        const open = isOpen(group.id)
        return (
          <section key={group.id} className="flex flex-col gap-1">
            <button
              type="button"
              aria-expanded={open}
              aria-controls={open ? `nav-group-${group.id}` : undefined}
              onClick={() => toggle(group.id)}
              className="flex h-10 w-full items-center gap-3 rounded-lg px-3 text-sidebar-foreground hover:bg-sidebar-accent hover:text-sidebar-accent-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-sidebar focus-visible:outline-none"
            >
              <span className="flex-1 truncate text-left text-[11px] font-medium tracking-wider uppercase">{label}</span>
              <ChevronRight className={cn('size-4 shrink-0 transition-transform motion-reduce:transition-none', open && 'rotate-90')} aria-hidden="true" />
            </button>
            {open && (
              <ul id={`nav-group-${group.id}`} className="flex flex-col gap-1">
                {group.items.map((item) => (
                  <li key={item.to}>
                    <NavItemLink item={item} items={items} onNavigate={onNavigate} />
                  </li>
                ))}
              </ul>
            )}
          </section>
        )
      })}
    </div>
  )
}

export function Sidebar() {
  const { t } = useTranslation()
  const storedCollapsed = useUiStore((state) => state.sidebarCollapsed)
  const pinned = useUiStore((state) => state.sidebarPinned)
  const compactRange = useMediaQuery('(min-width: 1024px) and (max-width: 1279.98px)')
  const collapsed = pinned ? storedCollapsed : compactRange || storedCollapsed
  const toggleSidebar = useUiStore((state) => state.toggleSidebar)

  return (
    <aside
      className={cn(
        'sticky top-0 hidden h-dvh shrink-0 flex-col border-r border-sidebar-border bg-sidebar transition-[width] duration-200 lg:flex',
        collapsed ? 'w-14' : 'w-[232px]',
      )}
    >
      <div className={cn('flex h-16 items-center px-4', collapsed && 'justify-center px-0')}>
        <BrandMark collapsed={collapsed} />
      </div>
      <nav aria-label={t('nav.mainNavigation')} className="flex-1 overflow-y-auto px-3 py-2">
        <NavGroups collapsed={collapsed} />
      </nav>
      <div className={cn('border-t border-sidebar-border p-3', collapsed && 'flex justify-center')}>
        <Button
          variant="ghost"
          size={collapsed ? 'icon' : 'sm'}
          onClick={toggleSidebar}
          aria-label={collapsed ? t('nav.expandSidebar') : t('nav.collapseSidebar')}
          aria-expanded={!collapsed}
          className={cn(!collapsed && 'w-full justify-start text-muted-foreground')}
        >
          {collapsed ? <PanelLeftOpen aria-hidden="true" /> : <PanelLeftClose aria-hidden="true" />}
          {!collapsed && t('nav.collapseSidebar')}
        </Button>
      </div>
    </aside>
  )
}
