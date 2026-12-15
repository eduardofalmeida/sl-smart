import type { NavItem } from './nav-items'

export function normalizeSearch(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

export function filterNavItems(items: NavItem[], query: string, translate: (key: string) => string): NavItem[] {
  const needle = normalizeSearch(query)
  if (!needle) return items
  return items.filter((item) => {
    const haystack = [translate(item.labelKey), ...(item.keywords ?? [])].map(normalizeSearch).join(' ')
    return haystack.includes(needle)
  })
}
