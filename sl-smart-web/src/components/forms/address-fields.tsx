import * as React from 'react'
import { useFormContext } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { SelectField, TextField } from '@/components/ui/form-fields'
import { ApiError } from '@/lib/api/api-error'
import { lookupCep } from '@/lib/cep'
import { UF_LIST } from '@/lib/forms'

const UF_OPTIONS = UF_LIST.map((uf) => ({ value: uf, label: uf }))

/** Bloco de endereço; espera um campo `address` (AddressForm) no formulário do contexto. */
export function AddressFields() {
  const { t } = useTranslation()
  const form = useFormContext()
  const zip = form.watch('address.zipCode') as string | undefined
  const [hint, setHint] = React.useState('')
  const skipInitial = React.useRef(true)
  const request = React.useRef(0)

  React.useEffect(() => {
    const digits = (zip ?? '').replace(/\D/g, '')
    if (skipInitial.current) {
      skipInitial.current = false
      return
    }
    if (digits.length !== 8) {
      void Promise.resolve().then(() => setHint(''))
      return
    }
    const current = ++request.current
    void Promise.resolve().then(() => setHint(t('address.lookingUp')))
    lookupCep(digits)
      .then((found) => {
        if (current !== request.current) return
        setHint('')
        form.clearErrors('address.zipCode')
        const fill = (name: string, value: string) => {
          if (!value) return
          form.setValue(name, value, { shouldDirty: true, shouldValidate: true })
        }
        fill('address.street', found.street)
        fill('address.district', found.district)
        fill('address.city', found.city)
        fill('address.state', found.state)
        const complement = form.getValues('address.complement') as string | undefined
        if (!complement?.trim()) fill('address.complement', found.complement)
        form.setFocus('address.number')
      })
      .catch((error: unknown) => {
        if (current !== request.current) return
        setHint('')
        form.setError('address.zipCode', { type: 'cep', message: ApiError.from(error).message })
      })
  }, [zip, form, t])

  return (
    <fieldset className="grid gap-4 sm:grid-cols-6">
      <legend className="mb-2 text-sm font-semibold">{t('address.title')}</legend>
      <TextField
        name="address.zipCode"
        label={t('address.zipCode')}
        mask="cep"
        autoComplete="postal-code"
        description={hint || undefined}
        className="sm:col-span-2"
      />
      <TextField name="address.street" label={t('address.street')} autoComplete="address-line1" className="sm:col-span-4" />
      <TextField name="address.number" label={t('address.number')} className="sm:col-span-2" />
      <TextField name="address.complement" label={t('address.complement')} autoComplete="address-line2" className="sm:col-span-4" />
      <TextField name="address.district" label={t('address.district')} className="sm:col-span-3" />
      <TextField name="address.city" label={t('address.city')} autoComplete="address-level2" className="sm:col-span-2" />
      <SelectField name="address.state" label={t('address.state')} options={UF_OPTIONS} placeholder="—" className="sm:col-span-1" />
    </fieldset>
  )
}
