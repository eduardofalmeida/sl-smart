import { describe, expect, it } from 'vitest'
import {
  hasOpenDeliveryHours,
  hasUsableAddress,
  isCompanyReady,
  isStoreProfileReady,
} from './setup-checklist'

describe('setup-checklist', () => {
  it('exige rua e cidade no endereço', () => {
    expect(hasUsableAddress({ street: 'Rua A', city: 'SP' })).toBe(true)
    expect(hasUsableAddress({ street: 'Rua A' })).toBe(false)
    expect(hasUsableAddress(undefined)).toBe(false)
  })

  it('marca loja pronta com endereço, contato e slug', () => {
    expect(
      isStoreProfileReady({
        id: '1',
        name: 'Loja',
        slug: 'loja',
        type: 'ADEGA',
        timezone: 'America/Sao_Paulo',
        active: true,
        createdAt: '',
        updatedAt: '',
        version: 0,
        phone: '11999990000',
        address: { street: 'Rua A', city: 'São Paulo' },
      }),
    ).toBe(true)
    expect(
      isStoreProfileReady({
        id: '1',
        name: 'Loja',
        slug: 'loja',
        type: 'ADEGA',
        timezone: 'America/Sao_Paulo',
        active: true,
        createdAt: '',
        updatedAt: '',
        version: 0,
      }),
    ).toBe(false)
  })

  it('aceita telefone ou e-mail na empresa', () => {
    expect(isCompanyReady({
      id: 'c',
      legalName: 'A',
      tradeName: 'A',
      document: '1',
      timezone: 'America/Sao_Paulo',
      locale: 'pt-BR',
      currency: 'BRL',
      status: 'ACTIVE',
      createdAt: '',
      updatedAt: '',
      version: 0,
      phone: '1133334444',
    })).toBe(true)
    expect(isCompanyReady({
      id: 'c',
      legalName: 'A',
      tradeName: 'A',
      document: '1',
      timezone: 'America/Sao_Paulo',
      locale: 'pt-BR',
      currency: 'BRL',
      status: 'ACTIVE',
      createdAt: '',
      updatedAt: '',
      version: 0,
    })).toBe(false)
  })

  it('exige ao menos um dia aberto no horário', () => {
    expect(hasOpenDeliveryHours([])).toBe(false)
    expect(hasOpenDeliveryHours([{ closed: true }])).toBe(false)
    expect(hasOpenDeliveryHours([{ closed: false, openTime: '18:00:00' }])).toBe(true)
  })
})
