import { useTranslation } from 'react-i18next'
import { formatMoney } from '@/lib/format'
import type { DeliveryOrder } from '../api/delivery-api'

/** Ticket oculto na tela e usado em window.print (mesmo CSS de .print-ticket). */
export function DeliveryOrderTicket({ order }: { order: DeliveryOrder }) {
  const { t } = useTranslation()
  return (
    <div className="print-ticket" aria-hidden="true">
      <p className="print-ticket__title">{order.number}</p>
      <p className="print-ticket__meta">
        {order.fulfillment === 'PICKUP' ? t('delivery.pickup') : t('delivery.delivery')}
        {' · '}
        {order.customerName} · {order.customerPhone}
      </p>
      <p className="print-ticket__meta">{order.addressLine}</p>
      <hr className="print-ticket__rule" />
      <ul className="print-ticket__items">
        {order.items.map((item) => (
          <li key={item.id} className="print-ticket__line">
            <div className="print-ticket__row">
              <span>{item.quantity} {item.displayName}</span>
              <span>{formatMoney(item.lineTotal)}</span>
            </div>
          </li>
        ))}
      </ul>
      <hr className="print-ticket__rule" />
      <div className="print-ticket__row print-ticket__total">
        <span>Total</span>
        <span>{formatMoney(order.total)}</span>
      </div>
      <p className="print-ticket__footer">{order.paymentKind}</p>
    </div>
  )
}
