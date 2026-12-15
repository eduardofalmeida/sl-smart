import type { Plan, Subscription } from '../api/billing-api'

/** Fim do teste, ou fim do período. Assinatura cancelada não entra na fila de vencimento. */
export function subscriptionDueAt(row: Subscription): string | undefined {
  if (row.status === 'CANCELLED') return undefined
  if (row.status === 'TRIAL') return row.trialEndsAt ?? row.currentPeriodEnd
  return row.currentPeriodEnd
}

/** Valor que a cobrança manual registra: preço do ciclo, sem ratear o anual. */
export function cycleAmount(row: Subscription): string {
  return row.billingCycle === 'YEARLY' ? row.plan.yearlyPrice : row.plan.monthlyPrice
}

export function enabledFeatures(plan: Plan): Array<'delivery' | 'whatsapp' | 'finance' | 'reports'> {
  const features: Array<'delivery' | 'whatsapp' | 'finance' | 'reports'> = []
  if (plan.deliveryEnabled) features.push('delivery')
  if (plan.whatsappEnabled) features.push('whatsapp')
  if (plan.financeEnabled) features.push('finance')
  if (plan.advancedReports) features.push('reports')
  return features
}
