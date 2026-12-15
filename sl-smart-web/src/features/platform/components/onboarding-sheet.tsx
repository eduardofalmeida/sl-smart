import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { SelectField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { STORE_TYPES, type StoreType } from '@/features/auth/types'
import { emptyToUndefined } from '@/lib/format'
import { EMAIL_PATTERN, passwordProblem, PHONE_PATTERN, reportFormError } from '@/lib/forms'
import { BRAZIL_TIMEZONES, DEFAULT_TIMEZONE } from '@/lib/timezones'
import { platformApi, platformKeys } from '../api/platform-api'

interface OnboardingForm {
  company: { legalName: string; tradeName: string; document: string; email: string; phone: string; timezone: string }
  store: { name: string; type: string }
  owner: { fullName: string; email: string; phone: string; password: string }
}

const FIELDS = [
  'company.legalName', 'company.tradeName', 'company.document', 'company.email', 'company.phone', 'company.timezone',
  'store.name', 'store.type',
  'owner.fullName', 'owner.email', 'owner.phone', 'owner.password',
] as const

const DEFAULTS: OnboardingForm = {
  company: { legalName: '', tradeName: '', document: '', email: '', phone: '', timezone: DEFAULT_TIMEZONE },
  store: { name: '', type: '' },
  owner: { fullName: '', email: '', phone: '', password: '' },
}

function OnboardingContent({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const required = (max: number) =>
    z.string().trim().min(1, t('validation.required')).max(max, t('validation.maxLength', { count: max }))
  const optionalEmail = z.string().trim().refine((v) => v === '' || EMAIL_PATTERN.test(v), t('validation.email'))
  const phone = z.string().trim().regex(PHONE_PATTERN, t('validation.phone'))

  const schema = z.object({
    company: z.object({
      legalName: required(160),
      tradeName: required(120),
      document: z
        .string()
        .trim()
        .refine((v) => v.replace(/[^0-9A-Za-z]/g, '').length === 14, t('validation.cnpj')),
      email: optionalEmail,
      phone,
      timezone: z.string().min(1, t('validation.required')),
    }),
    store: z.object({ name: required(120), type: z.string().min(1, t('validation.required')) }),
    owner: z.object({
      fullName: required(120),
      email: z.string().trim().regex(EMAIL_PATTERN, t('validation.email')),
      phone,
      password: z.string().superRefine((value, ctx) => {
        const problem = passwordProblem(value)
        if (problem) ctx.addIssue({ code: 'custom', message: t(`validation.password.${problem}`) })
      }),
    }),
  })

  const form = useForm<OnboardingForm>({ resolver: zodResolver(schema), defaultValues: DEFAULTS })

  const onboard = useMutation({
    mutationFn: (values: OnboardingForm) =>
      platformApi.onboard({
        company: {
          legalName: values.company.legalName.trim(),
          tradeName: values.company.tradeName.trim(),
          document: values.company.document.trim(),
          email: emptyToUndefined(values.company.email),
          phone: emptyToUndefined(values.company.phone),
          timezone: values.company.timezone,
        },
        store: { name: values.store.name.trim(), type: values.store.type as StoreType },
        owner: {
          fullName: values.owner.fullName.trim(),
          email: values.owner.email.trim(),
          phone: emptyToUndefined(values.owner.phone),
          password: values.owner.password,
        },
      }),
    onSuccess: async (result) => {
      await queryClient.invalidateQueries({ queryKey: platformKeys.all })
      toast.success(t('platform.onboarded', { name: result.company.tradeName }))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  const typeOptions = STORE_TYPES.map((type) => ({ value: type, label: t(`stores.types.${type}`) }))

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => onboard.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-6">
          <fieldset className="grid gap-4 sm:grid-cols-2">
            <legend className="mb-2 text-sm font-semibold">{t('platform.companySection')}</legend>
            <TextField name="company.legalName" label={t('company.legalName')} className="sm:col-span-2" />
            <TextField name="company.tradeName" label={t('company.tradeName')} />
            <TextField name="company.document" label={t('company.document')} description={t('platform.documentHint')} mask="document" />
            <TextField name="company.email" label={t('common.email')} type="email" autoComplete="off" />
            <TextField name="company.phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="off" />
            <SelectField name="company.timezone" label={t('common.timezone')} options={BRAZIL_TIMEZONES} className="sm:col-span-2" />
          </fieldset>
          <fieldset className="grid gap-4 sm:grid-cols-2">
            <legend className="mb-2 text-sm font-semibold">{t('platform.storeSection')}</legend>
            <TextField name="store.name" label={t('common.name')} />
            <SelectField name="store.type" label={t('stores.type')} options={typeOptions} placeholder={t('common.select')} />
          </fieldset>
          <fieldset className="grid gap-4 sm:grid-cols-2">
            <legend className="mb-2 text-sm font-semibold">{t('platform.ownerSection')}</legend>
            <TextField name="owner.fullName" label={t('users.fullName')} autoComplete="off" className="sm:col-span-2" />
            <TextField name="owner.email" label={t('common.email')} type="email" autoComplete="off" description={t('users.emailHint')} />
            <TextField name="owner.phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="off" />
            <TextField
              name="owner.password"
              label={t('users.provisionalPassword')}
              type="password"
              autoComplete="new-password"
              description={t('users.provisionalPasswordHint')}
              className="sm:col-span-2"
            />
          </fieldset>
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={onboard.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={onboard.isPending}>
            <Save aria-hidden="true" />
            {t('platform.onboard')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

export function OnboardingSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="2xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('platform.onboardTitle')}</SheetTitle>
          <SheetDescription>{t('platform.onboardDescription')}</SheetDescription>
        </SheetHeader>
        {open && <OnboardingContent onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}
