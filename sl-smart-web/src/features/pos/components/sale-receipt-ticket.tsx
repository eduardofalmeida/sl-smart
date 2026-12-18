import { useTranslation } from 'react-i18next'
import { formatDateTime, formatMoney } from '@/lib/format'
import type { Sale } from '../api/pos-api'

function money(value: string | number | null | undefined): number {
  if (value === null || value === undefined || value === '') return 0
  return Number(value)
}

/** Cupom da venda: visível só na impressão, no mesmo CSS da conta da comanda. */
export function SaleReceiptTicket({ sale, storeName }: { sale: Sale; storeName: string }) {
  const { t } = useTranslation()
  const discount = money(sale.discountAmount)
  const surcharge = money(sale.surchargeAmount)
  const serviceFee = money(sale.serviceFeeAmount)
  const change = money(sale.changeAmount)

  return (
    <div className="print-ticket" aria-hidden="true">
      <p className="print-ticket__store">{storeName}</p>
      <p className="print-ticket__title">{t('pos.receiptTitle')}</p>
      <p className="print-ticket__meta">{sale.number}</p>
      <p className="print-ticket__meta">{formatDateTime(sale.createdAt)}</p>
      <hr className="print-ticket__rule" />
      <ul className="print-ticket__items">
        {sale.items.map((item) => (
          <li key={item.id} className="print-ticket__line">
            <div className="print-ticket__row">
              <span>
                {item.quantity} {item.displayName}
              </span>
              <span>{formatMoney(item.lineTotal)}</span>
            </div>
            {item.addons.map((addon) => (
              <p key={`${item.id}-${addon.addonId}`} className="print-ticket__addon">
                + {addon.name}
              </p>
            ))}
            {item.notes ? <p className="print-ticket__addon">{item.notes}</p> : null}
          </li>
        ))}
      </ul>
      <hr className="print-ticket__rule" />
      <div className="print-ticket__row">
        <span>{t('pos.subtotal')}</span>
        <span>{formatMoney(sale.subtotal)}</span>
      </div>
      {discount > 0 ? (
        <div className="print-ticket__row">
          <span>{t('pos.discount')}</span>
          <span>-{formatMoney(sale.discountAmount)}</span>
        </div>
      ) : null}
      {surcharge > 0 ? (
        <div className="print-ticket__row">
          <span>{t('pos.surcharge')}</span>
          <span>{formatMoney(sale.surchargeAmount)}</span>
        </div>
      ) : null}
      {serviceFee > 0 ? (
        <div className="print-ticket__row">
          <span>{t('pos.serviceFee')}</span>
          <span>{formatMoney(sale.serviceFeeAmount)}</span>
        </div>
      ) : null}
      <div className="print-ticket__row print-ticket__total">
        <span>{t('pos.total')}</span>
        <span>{formatMoney(sale.total)}</span>
      </div>
      {sale.payments.map((payment) => (
        <div key={payment.id} className="print-ticket__row">
          <span>{t(`cash.kinds.${payment.kind}`)}</span>
          <span>{formatMoney(payment.amount)}</span>
        </div>
      ))}
      {change > 0 ? (
        <div className="print-ticket__row">
          <span>{t('pos.change')}</span>
          <span>{formatMoney(sale.changeAmount)}</span>
        </div>
      ) : null}
      <hr className="print-ticket__rule" />
      <p className="print-ticket__footer">{t('dining.ticket.thanks')}</p>
    </div>
  )
}
