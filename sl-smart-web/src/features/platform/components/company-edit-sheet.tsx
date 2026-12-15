import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { ADDRESS_FIELDS, addressSchema, toAddressForm, toAddressPayload, type AddressForm } from '@/components/forms/address'
import { AddressFields } from '@/components/forms/address-fields'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { SelectField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import type { Company } from '@/features/company/api/company-api'
import { emptyToUndefined, formatCnpj } from '@/lib/format'
import { EMAIL_PATTERN, PHONE_PATTERN, reportFormError } from '@/lib/forms'
import { BRAZIL_TIMEZONES } from '@/lib/timezones'
import { platformApi, platformKeys } from '../api/platform-api'

interface CompanyForm {
  legalName: string
  tradeName: string
  email: string
  phone: string
  timezone: string
  address: AddressForm
}

const FIELDS = ['legalName', 'tradeName', 'email', 'phone', 'timezone', ...ADDRESS_FIELDS] as const

export function CompanyEditSheet({
  company,
  open,
  onOpenChange,
}: {
  company: Company
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    legalName: z.string().trim().min(1, t('validation.required')).max(160, t('validation.maxLength', { count: 160 })),
    tradeName: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    email: z.string().trim().refine((value) => value === '' || EMAIL_PATTERN.test(value), t('validation.email')),
    phone: z.string().trim().regex(PHONE_PATTERN, t('validation.phone')),
    timezone: z.string().min(1, t('validation.required')),
    address: addressSchema(t),
  })
  const form = useForm<CompanyForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      legalName: company.legalName,
      tradeName: company.tradeName,
      email: company.email ?? '',
      phone: company.phone ?? '',
      timezone: company.timezone,
      address: toAddressForm(company.address),
    },
  })

  const save = useMutation({
    mutationFn: (values: CompanyForm) =>
      platformApi.updateTenant(company.id, {
        legalName: values.legalName.trim(),
        tradeName: values.tradeName.trim(),
        email: emptyToUndefined(values.email),
        phone: emptyToUndefined(values.phone),
        timezone: values.timezone,
        address: toAddressPayload(values.address),
        version: company.version,
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(platformKeys.tenant(company.id), updated)
      void queryClient.invalidateQueries({ queryKey: platformKeys.history(company.id, { page: 0, size: 10 }) })
      void queryClient.invalidateQueries({ queryKey: ['platform', 'tenant', company.id, 'history'] })
      toast.success(t('platform.companyUpdated'))
      onOpenChange(false)
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="2xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('platform.editCompany')}</SheetTitle>
          <SheetDescription>{t('platform.editCompanyHint')}</SheetDescription>
        </SheetHeader>
        <Form {...form}>
          <form className="flex min-h-0 flex-1 flex-col" noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))}>
            <SheetBody className="grid gap-4 py-4">
              <p className="text-sm text-muted-foreground">
                {t('company.document')}: <span className="font-medium text-foreground tabular-nums">{formatCnpj(company.document)}</span>
              </p>
              <div className="grid gap-4 sm:grid-cols-2">
                <TextField name="legalName" label={t('company.legalName')} autoComplete="organization" />
                <TextField name="tradeName" label={t('company.tradeName')} />
                <TextField name="email" label={t('common.email')} type="email" autoComplete="email" />
                <TextField name="phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="tel" />
                <SelectField name="timezone" label={t('common.timezone')} options={BRAZIL_TIMEZONES} />
              </div>
              <AddressFields />
            </SheetBody>
            <SheetFooter>
              <Button type="submit" loading={save.isPending}>
                <Save aria-hidden="true" />
                {t('common.save')}
              </Button>
            </SheetFooter>
          </form>
        </Form>
      </SheetContent>
    </Sheet>
  )
}
