import { useTranslation } from 'react-i18next'
import { formatDateTime, formatMoney } from '@/lib/format'
import type { Tab } from '../api/dining-api'
import { formatPercent } from './service-fee-value'

function money(value: string | number | null | undefined): number {
  if (value === null || value === undefined || value === '') return 0
  return Number(value)
}

/** Cupom da conta/pré-conta: visível só na impressão. */
export function TabCheckTicket({ tab, storeName }: { tab: Tab; storeName: string }) {
  const { t } = useTranslation()
  const lines = tab.items.filter((item) => item.status !== 'CANCELLED')
  const discount = money(tab.discountAmount)
  const surcharge = money(tab.surchargeAmount)
  // Depois do fechamento a taxa vem da venda; antes, da comanda (D-124).
  const serviceFee = tab.sale ? money(tab.sale.serviceFeeAmount) : money(tab.serviceFeeAmount)
  const title = tab.status === 'CLOSED' ? t('dining.ticket.closedTitle') : t('dining.ticket.checkTitle')

  return (
    <div className="print-ticket" aria-hidden="true">
      <p className="print-ticket__store">{storeName}</p>
      <p className="print-ticket__title">{title}</p>
      <p className="print-ticket__meta">
        {tab.number}
        {tab.tableName ? ` · ${tab.tableName}` : ''}
        {tab.guestName ? ` · ${tab.guestName}` : ''}
      </p>
      <p className="print-ticket__meta">
        {formatDateTime(tab.createdAt)}
        {tab.covers > 0 ? ` · ${t('dining.ticket.covers', { count: tab.covers })}` : ''}
      </p>
      <hr className="print-ticket__rule" />
      {lines.length === 0 ? (
        <p className="print-ticket__meta">{t('dining.emptyItems')}</p>
      ) : (
        <ul className="print-ticket__items">
          {lines.map((item) => (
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
      )}
      <hr className="print-ticket__rule" />
      <div className="print-ticket__row">
        <span>{t('dining.ticket.subtotal')}</span>
        <span>{formatMoney(tab.subtotal)}</span>
      </div>
      {discount > 0 ? (
        <div className="print-ticket__row">
          <span>{t('dining.ticket.discount')}</span>
          <span>-{formatMoney(tab.discountAmount)}</span>
        </div>
      ) : null}
      {surcharge > 0 ? (
        <div className="print-ticket__row">
          <span>{t('dining.ticket.surcharge')}</span>
          <span>{formatMoney(tab.surchargeAmount)}</span>
        </div>
      ) : null}
      {serviceFee > 0 ? (
        <div className="print-ticket__row">
          <span>{t('dining.serviceFee.line', { percent: formatPercent(tab.serviceFeePercent) })}</span>
          <span>{formatMoney(serviceFee)}</span>
        </div>
      ) : null}
      <div className="print-ticket__row print-ticket__total">
        <span>{t('dining.ticket.total')}</span>
        <span>{formatMoney(tab.total)}</span>
      </div>
      <hr className="print-ticket__rule" />
      <p className="print-ticket__footer">{t('dining.ticket.thanks')}</p>
    </div>
  )
}
