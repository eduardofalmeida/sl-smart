import { describe, expect, it } from 'vitest'
import { moneyCents, subtractMoney } from './money'

describe('dinheiro do financeiro', () => {
  it('subtrai centavos sem perder o sinal', () => {
    expect(moneyCents('20.00')).toBe(2000)
    expect(moneyCents('-1.05')).toBe(-105)
    expect(subtractMoney('20.00', '5.00')).toBe('15.00')
    expect(subtractMoney('5.00', '20.00')).toBe('-15.00')
  })
})