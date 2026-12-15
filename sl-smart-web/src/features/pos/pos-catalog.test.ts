import { describe, expect, it } from 'vitest'
import type { AddonGroup, Sale, StoreItem } from './api/pos-api'
import {
  addonSelection,
  findExact,
  invalidAddonGroup,
  isExactCode,
  lineAmount,
  requiresAddonChoice,
  saleNeedsReceipt,
  sameAddonIds,
} from './pos-catalog'

const beer: StoreItem = {
  variantId: 'v-1',
  productId: 'p-1',
  productName: 'Pilsen',
  displayName: 'Pilsen 600ml',
  code: 'PIL-600',
  barcodes: ['7891234567895'],
  type: 'STANDARD',
  unit: 'UN',
  ageRestricted: false,
  sendToKitchen: false,
  price: '8.90',
}

const sauce: AddonGroup = {
  id: 'g-1',
  name: 'Molho',
  minSelect: 1,
  maxSelect: 1,
  options: [
    { id: 'a-1', name: 'Barbecue', price: '2.00', active: true },
    { id: 'a-2', name: 'Inativo', price: '9.00', active: false },
  ],
}

describe('catálogo do PDV', () => {
  it('reconhece código interno e código de barras, e ignora o nome', () => {
    expect(isExactCode(beer, 'pil-600')).toBe(true)
    expect(isExactCode(beer, '7891 2345-67895')).toBe(true)
    expect(isExactCode(beer, 'Pilsen')).toBe(false)
    expect(findExact([beer], 'PIL-600')?.variantId).toBe('v-1')
  })

  it('exige escolha só quando há mínimo e soma o adicional por unidade', () => {
    expect(requiresAddonChoice([sauce])).toBe(true)
    expect(requiresAddonChoice([{ ...sauce, minSelect: 0 }])).toBe(false)
    expect(invalidAddonGroup([sauce], [])?.id).toBe('g-1')
    expect(invalidAddonGroup([sauce], ['a-1'])).toBeNull()
    expect(addonSelection([sauce], ['a-1'])).toEqual({ names: ['Barbecue'], unit: 2 })
    expect(lineAmount(8.9, 2, 3)).toBe(32.7)
    expect(sameAddonIds(['b', 'a'], ['a', 'b'])).toBe(true)
  })

  it('mantém o comprovante aberto quando há troco ou PIX pendente', () => {
    const base = {
      status: 'COMPLETED',
      changeAmount: '0.00',
      payments: [{ kind: 'CASH', status: 'CONFIRMED' }],
    } as Pick<Sale, 'status' | 'changeAmount' | 'payments'>
    expect(saleNeedsReceipt(base)).toBe(false)
    expect(saleNeedsReceipt({ ...base, changeAmount: '1.10' })).toBe(true)
    expect(saleNeedsReceipt({ ...base, status: 'AWAITING_PAYMENT' })).toBe(true)
    expect(saleNeedsReceipt({
      ...base,
      payments: [{ kind: 'PIX', status: 'PENDING' }] as Sale['payments'],
    })).toBe(true)
  })
})
