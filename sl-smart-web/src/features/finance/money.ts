/** Centavos inteiros a partir de um decimal da API (`12.30` ou `-1.05`). */
export function moneyCents(value: string | number | null | undefined): number {
  if (value === null || value === undefined || value === '') return 0
  const text = String(value).trim()
  const negative = text.startsWith('-')
  const [wholeRaw, fracRaw = ''] = text.replace('-', '').split('.')
  const whole = Number(wholeRaw || '0')
  const frac = Number((fracRaw + '00').slice(0, 2))
  if (!Number.isFinite(whole) || !Number.isFinite(frac)) return 0
  const cents = whole * 100 + frac
  return negative ? -cents : cents
}

export function centsToAmount(cents: number): string {
  const sign = cents < 0 ? '-' : ''
  const abs = Math.abs(cents)
  return `${sign}${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, '0')}`
}

export function subtractMoney(left: string | number, right: string | number): string {
  return centsToAmount(moneyCents(left) - moneyCents(right))
}

export function addMoney(left: string | number, right: string | number): string {
  return centsToAmount(moneyCents(left) + moneyCents(right))
}
