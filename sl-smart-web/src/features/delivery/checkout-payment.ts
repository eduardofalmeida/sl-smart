import type { PaymentKind } from '@/features/pos/api/pos-api'
import { parseDecimal } from '@/lib/format'

export const STOREFRONT_PAYMENT_KINDS: PaymentKind[] = ['CASH', 'PIX', 'DEBIT', 'CREDIT']

export interface CheckoutPaymentValue {
  paymentKind?: PaymentKind
  changeFor?: string
  payments: Array<{ kind: PaymentKind; amount: string }>
}

export function buildCheckoutPaymentPayload(
  value: CheckoutPaymentValue,
  total: string | undefined,
): { paymentKind?: PaymentKind; changeFor?: string; payments: Array<{ kind: PaymentKind; amount: string }> } | { error: string } {
  const lines = value.payments.length > 0
    ? value.payments
    : [{ kind: value.paymentKind ?? 'CASH', amount: total ?? '0' }]

  const parsed = lines.map((line) => {
    const amount = parseDecimal(line.amount) ?? (lines.length === 1 ? total : undefined)
    return { kind: line.kind, amount }
  })

  if (parsed.some((line) => !line.amount)) {
    return { error: 'Informe o valor de cada forma de pagamento.' }
  }
  if (parsed.length === 2 && parsed[0]!.kind === parsed[1]!.kind) {
    return { error: 'No pagamento misto use dois meios diferentes.' }
  }
  if (total && parsed.length === 2) {
    const sum = parsed.reduce((acc, line) => acc + Number(line.amount), 0)
    if (Math.abs(sum - Number(total)) > 0.009) {
      return { error: 'A soma dos pagamentos deve ser igual ao total do pedido.' }
    }
  }

  const cashAmount = parsed
    .filter((line) => line.kind === 'CASH')
    .reduce((acc, line) => acc + Number(line.amount), 0)
  const changeFor = parseDecimal(value.changeFor)
  if (changeFor && cashAmount <= 0) {
    return { error: 'Troco só se aplica quando houver pagamento em dinheiro.' }
  }
  if (changeFor && Number(changeFor) < cashAmount) {
    return { error: 'O valor para troco deve ser maior ou igual à parte em dinheiro.' }
  }

  return {
    paymentKind: parsed[0]?.kind,
    changeFor: changeFor && cashAmount > 0 ? changeFor : undefined,
    payments: parsed.map((line) => ({ kind: line.kind, amount: line.amount! })),
  }
}
