import { describe, expect, it } from 'vitest'
import { applyMask, maskDecimal, parseDecimal } from './format'

describe('máscaras de digitação', () => {
  it('formata preço com milhar e vírgula decimal', () => {
    expect(maskDecimal('22.00', 2)).toBe('22,00')
    expect(maskDecimal('1234', 2)).toBe('1.234')
    expect(maskDecimal('1.234,5', 2)).toBe('1.234,5')
    expect(maskDecimal('1000.00', 2)).toBe('1.000,00')
    expect(parseDecimal('1.234,56')).toBe('1234.56')
    expect(parseDecimal('22,00')).toBe('22.00')
    expect(parseDecimal('18.00')).toBe('18.00')
  })

  it('formata CEP, telefone, documento e códigos fiscais', () => {
    expect(applyMask('cep', '01310100')).toBe('01310-100')
    expect(applyMask('phone', '11999990000')).toBe('(11) 99999-0000')
    expect(applyMask('phone', '1133334444')).toBe('(11) 3333-4444')
    expect(applyMask('document', '11222333000181')).toBe('11.222.333/0001-81')
    expect(applyMask('document', '12345678901')).toBe('123.456.789-01')
    expect(applyMask('ncm', '22030000')).toBe('2203.00.00')
    expect(applyMask('cest', '0300100')).toBe('03.001.00')
    expect(applyMask('cfop', '5102')).toBe('5.102')
  })
})
