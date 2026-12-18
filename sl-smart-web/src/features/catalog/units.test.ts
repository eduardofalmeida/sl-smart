import { describe, expect, it } from 'vitest'
import { compatibleUnits } from './units'

describe('unidades da ficha técnica', () => {
  it('oferece as unidades conversíveis de cada insumo', () => {
    expect(compatibleUnits('L')).toEqual(['L', 'ML'])
    expect(compatibleUnits('G')).toEqual(['KG', 'G'])
    expect(compatibleUnits('UN')).toEqual(['UN', 'DZ'])
    expect(compatibleUnits('CX')).toEqual(['CX'])
    expect(compatibleUnits(undefined)).toEqual([])
  })
})
