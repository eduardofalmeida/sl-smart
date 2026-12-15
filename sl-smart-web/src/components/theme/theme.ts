import type { ThemePreference } from '@/stores/ui-store'

export const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)'

export function resolveIsDark(theme: ThemePreference, systemPrefersDark: boolean): boolean {
  return theme === 'dark' || (theme === 'system' && systemPrefersDark)
}
