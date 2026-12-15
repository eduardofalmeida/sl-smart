import type { PublicStore } from '../api/delivery-api'

export function digitsOnly(value: string) {
  return value.replace(/\D/g, '')
}

/** Link wa.me com DDI 55 quando faltar. Texto opcional já codificado. */
export function whatsappHref(phone: string | undefined, text?: string) {
  if (!phone) return null
  const digits = digitsOnly(phone)
  if (digits.length < 10) return null
  const e164 = digits.startsWith('55') ? digits : `55${digits}`
  const base = `https://wa.me/${e164}`
  if (!text) return base
  return `${base}?text=${encodeURIComponent(text)}`
}

export function formatStoreAddress(address?: PublicStore['address']) {
  if (!address) return null
  const street = [address.street, address.number].filter(Boolean).join(', ')
  const place = [address.district, address.city, address.state].filter(Boolean).join(' · ')
  const line = [street, address.complement, place].filter(Boolean).join(' — ')
  return line || null
}

export function todayWeekday() {
  const day = new Date().getDay()
  return day === 0 ? 7 : day
}

export function clock(value?: string) {
  return value ? value.slice(0, 5) : ''
}
