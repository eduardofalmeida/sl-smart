import type { TFunction } from 'i18next'
import { z } from 'zod'
import type { Address } from '@/features/stores/api/stores-api'
import { emptyToUndefined } from '@/lib/format'
import { ZIP_PATTERN } from '@/lib/forms'

export interface AddressForm {
  street: string
  number: string
  complement: string
  district: string
  city: string
  state: string
  zipCode: string
}

export const ADDRESS_FIELDS = [
  'address.street',
  'address.number',
  'address.complement',
  'address.district',
  'address.city',
  'address.state',
  'address.zipCode',
] as const

/** Mesmos limites do AddressDto no backend. */
export function addressSchema(t: TFunction) {
  const max = (size: number) => z.string().max(size, t('validation.maxLength', { count: size }))
  return z.object({
    street: max(160),
    number: max(20),
    complement: max(80),
    district: max(80),
    city: max(80),
    state: z.string(),
    zipCode: z.string().trim().regex(ZIP_PATTERN, t('validation.zipCode')),
  })
}

export function toAddressForm(address: Address | undefined): AddressForm {
  return {
    street: address?.street ?? '',
    number: address?.number ?? '',
    complement: address?.complement ?? '',
    district: address?.district ?? '',
    city: address?.city ?? '',
    state: address?.state ?? '',
    zipCode: address?.zipCode ?? '',
  }
}

/** Endereço totalmente vazio não é enviado. */
export function toAddressPayload(form: AddressForm): Address | undefined {
  const address: Address = {
    street: emptyToUndefined(form.street),
    number: emptyToUndefined(form.number),
    complement: emptyToUndefined(form.complement),
    district: emptyToUndefined(form.district),
    city: emptyToUndefined(form.city),
    state: emptyToUndefined(form.state),
    zipCode: emptyToUndefined(form.zipCode),
  }
  return Object.values(address).some((value) => value !== undefined) ? address : undefined
}
