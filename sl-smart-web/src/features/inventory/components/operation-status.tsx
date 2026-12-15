import { Badge, type BadgeProps } from '@/components/ui/badge'

const TONE: Record<string, NonNullable<BadgeProps['variant']>> = {
  IN_TRANSIT: 'info',
  DRAFT: 'secondary',
  SENT: 'info',
  PARTIALLY_RECEIVED: 'warning',
  RECEIVED: 'success',
  APPLIED: 'success',
  CANCELLED: 'secondary',
}

export function OperationStatus({ status, label }: { status: string; label: string }) {
  return <Badge variant={TONE[status] ?? 'outline'}>{label}</Badge>
}
