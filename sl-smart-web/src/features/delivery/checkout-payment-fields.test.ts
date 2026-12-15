import { describe, expect, it } from 'vitest'
import { buildCheckoutPaymentPayload } from './checkout-payment'

describe('buildCheckoutPaymentPayload', () => {
  it('aceita um meio com total', () => {
    const result = buildCheckoutPaymentPayload(
      { paymentKind: 'PIX', payments: [{ kind: 'PIX', amount: '40.00' }] },
      '40.00',
    )
    expect(result).toMatchObject({
      paymentKind: 'PIX',
      payments: [{ kind: 'PIX', amount: '40.00' }],
    })
  })

  it('aceita misto e troco em dinheiro', () => {
    const result = buildCheckoutPaymentPayload(
      {
        payments: [
          { kind: 'CASH', amount: '15,00' },
          { kind: 'CREDIT', amount: '25,00' },
        ],
        changeFor: '50,00',
      },
      '40.00',
    )
    expect(result).toMatchObject({
      changeFor: '50.00',
      payments: [
        { kind: 'CASH', amount: '15.00' },
        { kind: 'CREDIT', amount: '25.00' },
      ],
    })
  })

  it('recusa soma diferente do total', () => {
    const result = buildCheckoutPaymentPayload(
      {
        payments: [
          { kind: 'CASH', amount: '10' },
          { kind: 'PIX', amount: '10' },
        ],
      },
      '40.00',
    )
    expect(result).toEqual({ error: 'A soma dos pagamentos deve ser igual ao total do pedido.' })
  })
})
