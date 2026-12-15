import { useTranslation } from 'react-i18next'
import { Badge } from '@/components/ui/badge'
import type { SubscriptionPaymentStatus, SubscriptionStatus } from '../api/billing-api'

const SUBSCRIPTION_VARIANT = {
  ACTIVE: 'success',
  TRIAL: 'info',
  PAST_DUE: 'warning',
  CANCELLED: 'secondary',
} as const

const PAYMENT_VARIANT = {
  PAID: 'success',
  PENDING: 'warning',
  FAILED: 'destructive',
  CANCELLED: 'secondary',
} as const

export function SubscriptionStatusBadge({ status }: { status: SubscriptionStatus }) {
  const { t } = useTranslation()
  return <Badge variant={SUBSCRIPTION_VARIANT[status]}>{t(`billing.statuses.${status}`)}</Badge>
}

export function PaymentStatusBadge({ status }: { status: SubscriptionPaymentStatus }) {
  const { t } = useTranslation()
  return <Badge variant={PAYMENT_VARIANT[status]}>{t(`billing.paymentStatuses.${status}`)}</Badge>
}
