import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { CheckboxField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { emptyToUndefined, parseDecimal } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { customersApi, type Customer } from '../api/customers-api'

interface CustomerForm {
  name: string
  document: string
  email: string
  phone: string
  notes: string
  creditLimit: string
  marketingConsent: boolean
}

export function CustomerFormSheet({
  open,
  onOpenChange,
  customer,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  customer?: Customer
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{customer ? t('customers.editTitle') : t('customers.createTitle')}</SheetTitle>
          <SheetDescription>{t('customers.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <CustomerFormContent key={customer?.id ?? 'new'} customer={customer} onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function CustomerFormContent({ customer, onDone }: { customer?: Customer; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    name: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    document: z.string().max(20),
    email: z.string().max(254),
    phone: z.string().max(20),
    notes: z.string().max(255),
    creditLimit: z.string().max(16),
    marketingConsent: z.boolean(),
  })
  const form = useForm<CustomerForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: customer?.name ?? '',
      document: customer?.document ?? '',
      email: customer?.email ?? '',
      phone: customer?.phone ?? '',
      notes: customer?.notes ?? '',
      creditLimit: customer?.creditLimit ?? '0.00',
      marketingConsent: customer?.marketingConsent ?? false,
    },
  })
  const save = useMutation({
    mutationFn: (values: CustomerForm) => {
      const payload = {
        name: values.name.trim(),
        document: emptyToUndefined(values.document),
        email: emptyToUndefined(values.email),
        phone: emptyToUndefined(values.phone),
        notes: emptyToUndefined(values.notes),
        creditLimit: parseDecimal(values.creditLimit),
        marketingConsent: values.marketingConsent,
        version: customer?.version,
      }
      return customer ? customersApi.update(customer.id, payload) : customersApi.create(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['customers'] })
      toast.success(customer ? t('customers.updated') : t('customers.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, ['name', 'document', 'email', 'phone', 'notes', 'creditLimit']),
  })

  return (
    <Form {...form}>
      <form className="flex min-h-0 flex-1 flex-col" onSubmit={form.handleSubmit((values) => save.mutate(values))}>
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <TextField name="document" label={t('customers.document')} mask="document" />
          <TextField name="email" label={t('common.email')} />
          <TextField name="phone" label={t('common.phone')} mask="phone" type="tel" />
          <TextField name="creditLimit" label={t('customers.creditLimit')} mask="money" />
          <TextareaField name="notes" label={t('customers.notes')} />
          <CheckboxField name="marketingConsent" label={t('customers.marketingConsent')} />
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="submit" disabled={save.isPending}>
            <Save aria-hidden="true" />
            {t('common.save')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}
