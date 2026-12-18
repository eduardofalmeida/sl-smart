import type { MeasureUnit } from './api/catalog-api'

/** Unidades em que a ficha técnica pode ser digitada para um insumo (D-126); o backend converte. */
const FAMILIES: MeasureUnit[][] = [
  ['KG', 'G'],
  ['L', 'ML'],
  ['UN', 'DZ'],
]

export function compatibleUnits(unit: MeasureUnit | undefined): MeasureUnit[] {
  if (!unit) return []
  return FAMILIES.find((family) => family.includes(unit)) ?? [unit]
}

/** Embalagens de compra oferecidas no cadastro da variação. */
export const PURCHASE_UNITS: MeasureUnit[] = ['CX', 'PCT', 'DZ']
export const NO_PACKAGING = 'NONE'
