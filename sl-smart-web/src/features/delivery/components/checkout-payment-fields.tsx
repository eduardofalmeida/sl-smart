import * as React from 'react'
import { useTranslation } from 'react-i18next'
import { Checkbox } from '@/components/ui/checkbox'
import { MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import type { PaymentKind } from '@/features/pos/api/pos-api'
import { applyMask, formatMoney } from '@/lib/format'
import type { PublicStore } from '../api/delivery-api'
import { STOREFRONT_PAYMENT_KINDS, type CheckoutPaymentValue } from '../checkout-payment'

export type { CheckoutPaymentValue }

export function CheckoutPaymentFields({
  methods,
  total,
  value,
  onChange,
}: {
  methods: PublicStore['paymentMethods']
  total?: string
  value: CheckoutPaymentValue
  onChange: (next: CheckoutPaymentValue) => void
}) {
  const { t } = useTranslation()
  const available = React.useMemo(() => {
    const fromStore = methods
      .filter((row) => row.active && STOREFRONT_PAYMENT_KINDS.includes(row.kind))
      .map((row) => row.kind)
    const kinds = fromStore.length > 0 ? fromStore : STOREFRONT_PAYMENT_KINDS
    return [...new Set(kinds)]
  }, [methods])

  const split = value.payments.length === 2
  const primary = value.payments[0]?.kind ?? available[0] ?? 'CASH'
  const secondary = value.payments[1]?.kind ?? available.find((kind) => kind !== primary) ?? 'PIX'
  const amount1 = value.payments[0]?.amount ?? ''
  const amount2 = value.payments[1]?.amount ?? ''
  const hasCash = value.payments.some((row) => row.kind === 'CASH') || (!split && primary === 'CASH')

  const labelFor = (kind: PaymentKind) =>
    methods.find((row) => row.kind === kind)?.name ?? t(`storefront.paymentKinds.${kind}`)

  const setSingle = (kind: PaymentKind) => {
    onChange({
      paymentKind: kind,
      changeFor: kind === 'CASH' ? value.changeFor : undefined,
      payments: [{ kind, amount: total ?? '0' }],
    })
  }

  const setSplitMode = (enabled: boolean) => {
    if (!enabled) {
      setSingle(primary)
      return
    }
    const other = available.find((kind) => kind !== primary) ?? 'PIX'
    const half = total ? (Number(total) / 2).toFixed(2) : ''
    const rest = total && half ? (Number(total) - Number(half)).toFixed(2) : ''
    onChange({
      paymentKind: primary,
      changeFor: primary === 'CASH' || other === 'CASH' ? value.changeFor : undefined,
      payments: [
        { kind: primary, amount: half },
        { kind: other, amount: rest },
      ],
    })
  }

  return (
    <fieldset className="grid gap-3">
      <legend className="text-sm font-medium">{t('storefront.payment')}</legend>
      {!split ? (
        <div className="grid gap-2">
          {available.map((kind) => (
            <label key={kind} className="flex items-center gap-2 text-sm">
              <input
                type="radio"
                name="pay-kind"
                checked={primary === kind}
                onChange={() => setSingle(kind)}
              />
              {labelFor(kind)}
            </label>
          ))}
        </div>
      ) : (
        <div className="grid gap-3">
          {[0, 1].map((index) => {
            const kind = index === 0 ? primary : secondary
            const amount = index === 0 ? amount1 : amount2
            return (
              <div key={index} className="grid gap-2 rounded-lg border p-3">
                <Label htmlFor={`pay-kind-${index}`}>{t('storefront.paymentMethodN', { n: index + 1 })}</Label>
                <NativeSelect
                  id={`pay-kind-${index}`}
                  value={kind}
                  onChange={(event) => {
                    const nextKind = event.target.value as PaymentKind
                    const next = value.payments.map((row, i) =>
                      i === index ? { ...row, kind: nextKind } : row,
                    )
                    onChange({
                      paymentKind: next[0]?.kind,
                      changeFor: next.some((row) => row.kind === 'CASH') ? value.changeFor : undefined,
                      payments: next,
                    })
                  }}
                >
                  {available.map((option) => (
                    <option key={option} value={option}>{labelFor(option)}</option>
                  ))}
                </NativeSelect>
                <Label htmlFor={`pay-amount-${index}`}>{t('storefront.paymentAmount')}</Label>
                <MoneyInput
                  id={`pay-amount-${index}`}
                  value={applyMask('money', amount)}
                  onChange={(event) => {
                    const masked = applyMask('money', event.target.value)
                    const next = value.payments.map((row, i) =>
                      i === index ? { ...row, amount: masked } : row,
                    )
                    onChange({ ...value, payments: next })
                  }}
                />
              </div>
            )
          })}
          {total ? (
            <p className="text-xs text-muted-foreground">
              {t('storefront.paymentTotalHint', { total: formatMoney(total) })}
            </p>
          ) : null}
        </div>
      )}

      <label htmlFor="pay-split" className="flex items-center gap-2 text-sm">
        <Checkbox id="pay-split" checked={split} onCheckedChange={(checked) => setSplitMode(checked === true)} />
        {t('storefront.payWithTwoMethods')}
      </label>

      {hasCash ? (
        <div className="grid gap-2">
          <Label htmlFor="change-for">{t('storefront.changeFor')}</Label>
          <MoneyInput
            id="change-for"
            placeholder={t('storefront.changeForPlaceholder')}
            value={applyMask('money', value.changeFor ?? '')}
            onChange={(event) =>
              onChange({ ...value, changeFor: applyMask('money', event.target.value) || undefined })
            }
          />
          <p className="text-xs text-muted-foreground">{t('storefront.changeForHint')}</p>
        </div>
      ) : null}
    </fieldset>
  )
}
