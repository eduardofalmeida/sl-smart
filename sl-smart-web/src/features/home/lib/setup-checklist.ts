import type { Company } from '@/features/company/api/company-api'
import type { Address, Store } from '@/features/stores/api/stores-api'

export type SetupStepId = 'store' | 'company' | 'products' | 'delivery' | 'cash'

export interface SetupStepDefinition {
  id: SetupStepId
  to: string
}

export const SETUP_STEPS: readonly SetupStepDefinition[] = [
  { id: 'store', to: '/lojas' },
  { id: 'company', to: '/empresa' },
  { id: 'products', to: '/catalogo/produtos' },
  { id: 'delivery', to: '/delivery/config' },
  { id: 'cash', to: '/caixa' },
] as const

export function hasUsableAddress(address?: Address | null): boolean {
  if (!address) return false
  return Boolean(address.street?.trim() && address.city?.trim())
}

export function isStoreProfileReady(store?: Store | null): boolean {
  if (!store) return false
  const contact = Boolean(store.phone?.trim() || store.whatsapp?.trim())
  return hasUsableAddress(store.address) && contact && Boolean(store.slug?.trim())
}

export function isCompanyReady(company?: Company | null): boolean {
  if (!company) return false
  return Boolean(company.phone?.trim() || company.email?.trim())
}

export function hasOpenDeliveryHours(
  hours?: Array<{ closed: boolean; openTime?: string }> | null,
): boolean {
  if (!hours?.length) return false
  return hours.some((row) => !row.closed && Boolean(row.openTime))
}

export function dismissStorageKey(tenantId: string, storeId: string) {
  return `slsmart.setupChecklist.dismissed.${tenantId}.${storeId}`
}

export function readDismissed(tenantId: string, storeId: string): boolean {
  try {
    return localStorage.getItem(dismissStorageKey(tenantId, storeId)) === '1'
  } catch {
    return false
  }
}

export function writeDismissed(tenantId: string, storeId: string, value: boolean) {
  try {
    const key = dismissStorageKey(tenantId, storeId)
    if (value) localStorage.setItem(key, '1')
    else localStorage.removeItem(key)
  } catch {
    /* ignore quota / private mode */
  }
}
