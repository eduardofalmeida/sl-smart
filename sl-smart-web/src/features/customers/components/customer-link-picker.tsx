import * as React from 'react'
import { useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { ApiError } from '@/lib/api/api-error'
import { toastApiError } from '@/lib/toast-api-error'
import { customersApi, type Customer } from '../api/customers-api'
import { CustomerPicker } from './customer-picker'

const PHONE_DIGITS = /^\d{10,13}$/

/**
 * Busca o cliente por nome, telefone ou CPF e, quando não encontra, faz o cadastro rápido
 * (nome, telefone e CPF opcional). A validação definitiva é do servidor (D-121).
 */
export function CustomerLinkPicker({
  value,
  onChange,
  onCreated,
  id = 'customer-link',
}: {
  value: Customer | null
  onChange: (customer: Customer | null) => void
  /** Chamado após o cadastro rápido, para vincular sem pedir outra confirmação. */
  onCreated?: (customer: Customer) => void
  id?: string
}) {
  const { t } = useTranslation()
  const [creating, setCreating] = React.useState(false)
  const [name, setName] = React.useState('')
  const [phone, setPhone] = React.useState('')
  const [document, setDocument] = React.useState('')
  const [phoneHint, setPhoneHint] = React.useState<string>()
  const quick = useMutation({
    mutationFn: () => customersApi.quickCreate({
      name: name.trim(),
      phone: phone.trim(),
      document: document.trim() || undefined,
    }),
    onSuccess: (customer) => {
      onChange(customer)
      onCreated?.(customer)
      setCreating(false)
      setName('')
      setPhone('')
      setDocument('')
    },
    onError: (error) => {
      const apiError = ApiError.from(error)
      if (!apiError.fieldMessage('phone') && !apiError.fieldMessage('document')) toastApiError(error)
    },
  })
  const serverError = quick.error ? ApiError.from(quick.error) : null

  function submitOnEnter(event: React.KeyboardEvent<HTMLInputElement>) {
    if (event.key !== 'Enter') return
    event.preventDefault()
    submit()
  }

  function submit() {
    if (!name.trim()) return
    if (!PHONE_DIGITS.test(phone.replace(/\D/g, ''))) {
      setPhoneHint(t('customers.quickPhoneHint'))
      return
    }
    setPhoneHint(undefined)
    quick.mutate()
  }

  if (creating) {
    return (
      // Fica dentro de outros formulários (abrir comanda): sem <form> aninhado; Enter nos campos cadastra.
      <div role="group" className="grid gap-3" aria-label={t('customers.quickTitle')}>
        <p className="text-sm font-medium">{t('customers.quickTitle')}</p>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-name`}>{t('common.name')}</Label>
          <Input id={`${id}-name`} value={name} maxLength={120} required autoComplete="off" onKeyDown={submitOnEnter} onChange={(event) => setName(event.target.value)} />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-phone`}>{t('common.phone')}</Label>
          <Input
            id={`${id}-phone`}
            type="tel"
            inputMode="tel"
            value={phone}
            maxLength={20}
            required
            autoComplete="off"
            aria-invalid={Boolean(phoneHint || serverError?.fieldMessage('phone'))}
            aria-describedby={`${id}-phone-error`}
            onKeyDown={submitOnEnter}
            onChange={(event) => setPhone(event.target.value)}
          />
          <p id={`${id}-phone-error`} className="text-sm text-destructive">{phoneHint ?? serverError?.fieldMessage('phone')}</p>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-document`}>{t('customers.quickDocument')}</Label>
          <Input
            id={`${id}-document`}
            inputMode="numeric"
            value={document}
            maxLength={14}
            autoComplete="off"
            aria-invalid={Boolean(serverError?.fieldMessage('document'))}
            aria-describedby={`${id}-document-error`}
            onKeyDown={submitOnEnter}
            onChange={(event) => setDocument(event.target.value)}
          />
          <p id={`${id}-document-error`} className="text-sm text-destructive">{serverError?.fieldMessage('document')}</p>
        </div>
        <div className="flex flex-wrap justify-end gap-2">
          <Button type="button" variant="ghost" onClick={() => setCreating(false)}>{t('common.cancel')}</Button>
          <Button type="button" disabled={quick.isPending || !name.trim() || !phone.trim()} onClick={submit}>
            {t('customers.quickSave')}
          </Button>
        </div>
      </div>
    )
  }

  return (
    <div className="grid gap-2">
      <CustomerPicker id={id} label={t('customers.linkLabel')} value={value} onChange={onChange} />
      <Button type="button" variant="outline" className="justify-self-start" onClick={() => setCreating(true)}>
        {t('customers.quickNew')}
      </Button>
    </div>
  )
}
