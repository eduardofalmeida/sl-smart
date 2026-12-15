import { apiClient } from '@/lib/api/client'

export type BillingCycle = 'MONTHLY' | 'YEARLY'
export type SubscriptionStatus = 'TRIAL' | 'ACTIVE' | 'PAST_DUE' | 'CANCELLED'
export type SubscriptionPaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED'

export interface Plan {
  id: string
  code: string
  name: string
  description?: string
  monthlyPrice: string
  yearlyPrice: string
  maxStores: number
  maxUsers: number
  deliveryEnabled: boolean
  whatsappEnabled: boolean
  financeEnabled: boolean
  advancedReports: boolean
  active: boolean
  createdAt: string
  version: number
}

export interface Subscription {
  id: string
  tenantId: string
  tenantName: string
  plan: Plan
  status: SubscriptionStatus
  billingCycle: BillingCycle
  trialEndsAt?: string
  currentPeriodStart: string
  currentPeriodEnd: string
  createdAt: string
  version: number
}

export interface SubscriptionPayment {
  id: string
  subscriptionId: string
  amount: string
  status: SubscriptionPaymentStatus
  dueAt: string
  paidAt?: string
  reference?: string
}

export interface PlanWrite {
  name: string
  description?: string
  monthlyPrice: string
  yearlyPrice: string
  maxStores: number
  maxUsers: number
  deliveryEnabled: boolean
  whatsappEnabled: boolean
  financeEnabled: boolean
  advancedReports: boolean
  active: boolean
}

export interface PlatformMetrics {
  mrr: string
  activeSubscriptions: number
  trialSubscriptions: number
  pastDueSubscriptions: number
  companies: number
}

export const billingKeys = {
  plans: ['platform', 'plans'] as const,
  subscriptions: ['platform', 'subscriptions'] as const,
  metrics: ['platform', 'metrics'] as const,
  payments: (id: string) => ['platform', 'payments', id] as const,
}

export const billingApi = {
  plans() {
    return apiClient.get<Plan[]>('/platform/plans').then((r) => r.data)
  },
  createPlan(payload: PlanWrite & { code: string }) {
    return apiClient.post<Plan>('/platform/plans', payload).then((r) => r.data)
  },
  updatePlan(id: string, payload: PlanWrite & { version: number }) {
    return apiClient.put<Plan>(`/platform/plans/${id}`, payload).then((r) => r.data)
  },
  subscriptions() {
    return apiClient.get<Subscription[]>('/platform/subscriptions').then((r) => r.data)
  },
  changePlan(id: string, planId: string, billingCycle: BillingCycle) {
    return apiClient.post<Subscription>(`/platform/subscriptions/${id}/change-plan`, { planId, billingCycle }).then((r) => r.data)
  },
  recordPayment(id: string, amount: string, paid: boolean, reference?: string) {
    return apiClient
      .post(`/platform/subscriptions/${id}/payments`, { amount, paid, reference })
      .then((r) => r.data)
  },
  payments(id: string) {
    return apiClient.get<SubscriptionPayment[]>(`/platform/subscriptions/${id}/payments`).then((r) => r.data)
  },
  markDelinquent(id: string) {
    return apiClient.post<Subscription>(`/platform/subscriptions/${id}/mark-delinquent`).then((r) => r.data)
  },
  reactivate(id: string) {
    return apiClient.post<Subscription>(`/platform/subscriptions/${id}/reactivate`).then((r) => r.data)
  },
  processOverdue() {
    return apiClient.post<number>('/platform/billing/process-overdue').then((r) => r.data)
  },
  metrics() {
    return apiClient.get<PlatformMetrics>('/platform/metrics').then((r) => r.data)
  },
}
