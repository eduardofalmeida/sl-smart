import type { Tab } from '../api/dining-api'

/** "10%" ou "12,5%" no formato brasileiro. */
export function formatPercent(value: string | number | null | undefined): string {
  const number = Number(value ?? 0)
  return `${number.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%`
}

/** A comanda tem taxa de serviço quando a loja cobrava na abertura (D-124). */
export function hasServiceFee(tab: Pick<Tab, 'serviceFeePercent'>): boolean {
  return tab.serviceFeePercent !== undefined && tab.serviceFeePercent !== null
}
