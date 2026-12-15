import type { AddonGroup, Sale, StoreItem } from './api/pos-api'

/** Compara código interno e código de barras, sem espaços ou hífens. Nome não entra. */
export function compactCode(value: string): string {
  return value.trim().toLowerCase().replace(/[\s-]/g, '')
}

export function isExactCode(item: StoreItem, term: string): boolean {
  const needle = compactCode(term)
  if (!needle) return false
  if (item.code && compactCode(item.code) === needle) return true
  return item.barcodes.some((code) => compactCode(code) === needle)
}

export function findExact(items: StoreItem[], term: string): StoreItem | undefined {
  return items.find((item) => isExactCode(item, term))
}

export function visibleAddonGroups(groups: AddonGroup[]): AddonGroup[] {
  return groups
    .map((group) => ({ ...group, options: group.options.filter((option) => option.active) }))
    .filter((group) => group.options.length > 0 || group.minSelect > 0)
}

export function requiresAddonChoice(groups: AddonGroup[]): boolean {
  return visibleAddonGroups(groups).some((group) => group.minSelect > 0)
}

export function sameAddonIds(left: string[], right: string[]): boolean {
  if (left.length !== right.length) return false
  const a = [...left].sort()
  const b = [...right].sort()
  return a.every((id, index) => id === b[index])
}

export function addonGroupCount(group: AddonGroup, ids: string[]): number {
  return group.options.filter((option) => ids.includes(option.id)).length
}

/** Grupo fora do mínimo ou do máximo já exigidos pelo servidor. */
export function invalidAddonGroup(groups: AddonGroup[], ids: string[]): AddonGroup | null {
  for (const group of visibleAddonGroups(groups)) {
    const count = addonGroupCount(group, ids)
    if (count < group.minSelect || count > group.maxSelect) return group
  }
  return null
}

export function addonSelection(groups: AddonGroup[], ids: string[]): { names: string[]; unit: number } {
  const names: string[] = []
  let unit = 0
  for (const group of groups) {
    for (const option of group.options) {
      if (!ids.includes(option.id)) continue
      names.push(option.name)
      unit += Number(option.price)
    }
  }
  return { names, unit: Math.round(unit * 100) / 100 }
}

/** Preço da linha como o servidor: (unitário + adicionais) × quantidade. */
export function lineAmount(unitPrice: number, addonUnit: number, quantity: number): number {
  return Math.round((unitPrice + addonUnit) * quantity * 100) / 100
}

/** Comprovante bloqueante só com troco ou PIX ainda pendente. */
export function saleNeedsReceipt(sale: Pick<Sale, 'status' | 'changeAmount' | 'payments'>): boolean {
  if (Number(sale.changeAmount ?? 0) > 0) return true
  if (sale.status === 'AWAITING_PAYMENT') return true
  return sale.payments.some((payment) => payment.kind === 'PIX' && payment.status === 'PENDING')
}
