import { format, parseISO } from 'date-fns'
import { ptBR } from 'date-fns/locale'

/** 12ABC34501DE35 → 12.ABC.345/01DE-35 (aceita CNPJ numérico e alfanumérico). */
export function formatCnpj(value: string | null | undefined): string {
  if (!value) return ''
  const v = value.replace(/[^0-9A-Za-z]/g, '').toUpperCase()
  if (v.length !== 14) return value
  return `${v.slice(0, 2)}.${v.slice(2, 5)}.${v.slice(5, 8)}/${v.slice(8, 12)}-${v.slice(12)}`
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return ''
  return format(parseISO(iso), 'dd/MM/yyyy HH:mm', { locale: ptBR })
}

export function formatMoney(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return '—'
  const amount = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(amount)) return '—'
  return amount.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
}

/** Valor da API → texto do input (mantém a representação decimal, sem Number). */
export function moneyInput(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return ''
  return String(value)
}

/** Normaliza decimal digitado (vírgula, ponto ou milhar) para envio à API como string. */
export function parseDecimal(value: string | null | undefined): string | undefined {
  const trimmed = value?.trim()
  if (!trimmed) return undefined
  let normalized: string
  if (trimmed.includes(',')) {
    normalized = trimmed.replace(/\./g, '').replace(',', '.')
  } else if (/^\d{1,3}(\.\d{3})+$/.test(trimmed)) {
    normalized = trimmed.replace(/\./g, '')
  } else {
    normalized = trimmed
  }
  normalized = normalized.replace(/\.$/, '')
  return normalized || undefined
}

export const MONEY_PATTERN = /^(\d{1,3}(\.\d{3})*|\d+)(,\d{0,2})?$|^\d+\.\d{1,2}$/
export const QUANTITY_PATTERN = /^(\d{1,3}(\.\d{3})*|\d+)(,\d{0,4})?$|^\d+\.\d{1,4}$/

export type FieldMask = 'money' | 'quantity' | 'cep' | 'phone' | 'document' | 'ncm' | 'cest' | 'cfop'

/** Máscara ao digitar. Preço e quantidade aceitam vírgula ou ponto e separam milhar. */
export function applyMask(mask: FieldMask, value: string): string {
  switch (mask) {
    case 'money':
      return maskDecimal(value, 2)
    case 'quantity':
      return maskDecimal(value, 4)
    case 'cep':
      return maskCep(value)
    case 'phone':
      return maskPhone(value)
    case 'document':
      return maskDocument(value)
    case 'ncm':
      return maskGroupedDigits(value, [4, 2, 2])
    case 'cest':
      return maskGroupedDigits(value, [2, 3, 2])
    case 'cfop':
      return maskGroupedDigits(value, [1, 3])
    default:
      return value
  }
}

export function maskDecimal(raw: string, fractionDigits: number): string {
  const text = raw.replace(/[^\d.,]/g, '')
  if (!text) return ''
  const trailingSeparator = /[.,]$/.test(text)
  let normalized = text
  const apiDecimal = new RegExp(`^\\d+\\.\\d{1,${fractionDigits}}$`)
  if (!normalized.includes(',') && apiDecimal.test(normalized)) {
    normalized = normalized.replace('.', ',')
  }
  const commaAt = normalized.indexOf(',')
  let whole: string
  let fraction: string | null
  if (commaAt >= 0) {
    whole = normalized.slice(0, commaAt).replace(/\D/g, '')
    fraction = normalized.slice(commaAt + 1).replace(/\D/g, '').slice(0, fractionDigits)
  } else if (trailingSeparator) {
    whole = normalized.replace(/\D/g, '')
    fraction = ''
  } else {
    whole = normalized.replace(/\D/g, '')
    fraction = null
  }
  whole = whole.replace(/^0+(?=\d)/, '')
  if (!whole && fraction === null) return ''
  if (!whole) whole = '0'
  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
  if (fraction === null) return grouped
  if (fraction === '') return `${grouped},`
  return `${grouped},${fraction}`
}

export function maskCep(raw: string): string {
  const digits = raw.replace(/\D/g, '').slice(0, 8)
  if (digits.length <= 5) return digits
  return `${digits.slice(0, 5)}-${digits.slice(5)}`
}

export function maskPhone(raw: string): string {
  const digits = raw.replace(/\D/g, '')
  if ((raw.trim().startsWith('+') || digits.startsWith('55')) && digits.length > 11) {
    const national = maskNationalPhone(digits.slice(2, 13))
    return national ? `+55 ${national}` : '+55'
  }
  return maskNationalPhone(digits.slice(0, 11))
}

function maskNationalPhone(digits: string): string {
  if (!digits) return ''
  if (digits.length <= 2) return `(${digits}`
  if (digits.length <= 6) return `(${digits.slice(0, 2)}) ${digits.slice(2)}`
  if (digits.length <= 10) return `(${digits.slice(0, 2)}) ${digits.slice(2, 6)}-${digits.slice(6)}`
  return `(${digits.slice(0, 2)}) ${digits.slice(2, 7)}-${digits.slice(7, 11)}`
}

export function maskDocument(raw: string): string {
  const compact = raw.replace(/[^0-9A-Za-z]/g, '').toUpperCase().slice(0, 14)
  if (/^[0-9]*$/.test(compact) && compact.length <= 11) {
    if (compact.length <= 3) return compact
    if (compact.length <= 6) return `${compact.slice(0, 3)}.${compact.slice(3)}`
    if (compact.length <= 9) return `${compact.slice(0, 3)}.${compact.slice(3, 6)}.${compact.slice(6)}`
    return `${compact.slice(0, 3)}.${compact.slice(3, 6)}.${compact.slice(6, 9)}-${compact.slice(9)}`
  }
  if (compact.length <= 2) return compact
  if (compact.length <= 5) return `${compact.slice(0, 2)}.${compact.slice(2)}`
  if (compact.length <= 8) return `${compact.slice(0, 2)}.${compact.slice(2, 5)}.${compact.slice(5)}`
  if (compact.length <= 12) return `${compact.slice(0, 2)}.${compact.slice(2, 5)}.${compact.slice(5, 8)}/${compact.slice(8)}`
  return `${compact.slice(0, 2)}.${compact.slice(2, 5)}.${compact.slice(5, 8)}/${compact.slice(8, 12)}-${compact.slice(12)}`
}

export function maskGroupedDigits(raw: string, groups: number[]): string {
  const max = groups.reduce((sum, size) => sum + size, 0)
  const digits = raw.replace(/\D/g, '').slice(0, max)
  const parts: string[] = []
  let index = 0
  for (const size of groups) {
    if (index >= digits.length) break
    parts.push(digits.slice(index, index + size))
    index += size
  }
  return parts.join('.')
}

export function formatQuantity(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return '—'
  const amount = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(amount)) return '—'
  return amount.toLocaleString('pt-BR', { minimumFractionDigits: 0, maximumFractionDigits: 3 })
}

/** Converte "" em undefined para campos opcionais enviados à API. */
export function emptyToUndefined(value: string | null | undefined): string | undefined {
  const trimmed = value?.trim()
  return trimmed ? trimmed : undefined
}
