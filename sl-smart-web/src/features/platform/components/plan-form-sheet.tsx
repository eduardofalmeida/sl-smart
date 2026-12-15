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
import { emptyToUndefined, MONEY_PATTERN, moneyInput, parseDecimal } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { billingApi, type Plan } from '../api/billing-api'

interface PlanFormValues {
  code: string
  name: string
  description: string
  monthlyPrice: string
  yearlyPrice: string
  maxStores: string
  maxUsers: string
  deliveryEnabled: boolean
  whatsappEnabled: boolean
  financeEnabled: boolean
  advancedReports: boolean
  active: boolean
}

const FIELDS = [
  'code',
  'name',
  'description',
  'monthlyPrice',
  'yearlyPrice',
  'maxStores',
  'maxUsers',
  'deliveryEnabled',
  'whatsappEnabled',
  'financeEnabled',
  'advancedReports',
  'active',
] as const

function PlanForm({ plan, onDone }: { plan: Plan | null; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const money = z.string().trim().regex(MONEY_PATTERN, t('billing.validation.money'))
  const limit = z
    .string()
    .trim()
    .regex(/^\d+$/, t('billing.validation.integer'))
    .refine((value) => Number(value) >= 1, t('billing.validation.minOne'))

  const schema = z.object({
    code: plan
      ? z.string()
      : z.string().trim().min(1, t('validation.required')).max(40, t('validation.maxLength', { count: 40 })),
    name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
    description: z.string().trim().max(255, t('validation.maxLength', { count: 255 })),
    monthlyPrice: money,
    yearlyPrice: money,
    maxStores: limit,
    maxUsers: limit,
    deliveryEnabled: z.boolean(),
    whatsappEnabled: z.boolean(),
    financeEnabled: z.boolean(),
    advancedReports: z.boolean(),
    active: z.boolean(),
  })

  const form = useForm<PlanFormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      code: plan?.code ?? '',
      name: plan?.name ?? '',
      description: plan?.description ?? '',
      monthlyPrice: moneyInput(plan?.monthlyPrice),
      yearlyPrice: moneyInput(plan?.yearlyPrice),
      maxStores: plan ? String(plan.maxStores) : '1',
      maxUsers: plan ? String(plan.maxUsers) : '1',
      deliveryEnabled: plan?.deliveryEnabled ?? false,
      whatsappEnabled: plan?.whatsappEnabled ?? false,
      financeEnabled: plan?.financeEnabled ?? false,
      advancedReports: plan?.advancedReports ?? false,
      active: plan?.active ?? true,
    },
  })

  const save = useMutation({
    mutationFn: (values: PlanFormValues) => {
      const payload = {
        name: values.name.trim(),
        description: emptyToUndefined(values.description),
        monthlyPrice: parseDecimal(values.monthlyPrice) ?? '0',
        yearlyPrice: parseDecimal(values.yearlyPrice) ?? '0',
        maxStores: Number(values.maxStores),
        maxUsers: Number(values.maxUsers),
        deliveryEnabled: values.deliveryEnabled,
        whatsappEnabled: values.whatsappEnabled,
        financeEnabled: values.financeEnabled,
        advancedReports: values.advancedReports,
        active: values.active,
      }
      return plan
        ? billingApi.updatePlan(plan.id, { ...payload, version: plan.version })
        : billingApi.createPlan({ ...payload, code: values.code.trim() })
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['platform'] })
      toast.success(plan ? t('billing.planUpdated') : t('billing.planCreated'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4 sm:grid-cols-2">
          {plan ? (
            <p className="text-sm text-muted-foreground sm:col-span-2">
              {t('billing.code')}: <span className="font-medium text-foreground">{plan.code}</span>. {t('billing.codeLocked')}
            </p>
          ) : (
            <TextField name="code" label={t('billing.code')} autoComplete="off" className="sm:col-span-2" />
          )}
          <TextField name="name" label={t('common.name')} autoComplete="off" className="sm:col-span-2" />
          <TextareaField name="description" label={t('common.description')} rows={2} className="sm:col-span-2" />
          <TextField name="monthlyPrice" label={t('billing.monthlyPrice')} mask="money" />
          <TextField name="yearlyPrice" label={t('billing.yearlyPrice')} mask="money" />
          <TextField name="maxStores" label={t('billing.maxStores')} inputMode="numeric" />
          <TextField name="maxUsers" label={t('billing.maxUsers')} inputMode="numeric" />
          <fieldset className="grid gap-3 sm:col-span-2">
            <legend className="text-sm font-medium">{t('billing.featuresTitle')}</legend>
            <p className="text-sm text-muted-foreground">{t('billing.featuresHint')}</p>
            <CheckboxField name="deliveryEnabled" label={t('billing.features.delivery')} />
            <CheckboxField name="whatsappEnabled" label={t('billing.features.whatsapp')} />
            <CheckboxField name="financeEnabled" label={t('billing.features.finance')} />
            <CheckboxField name="advancedReports" label={t('billing.features.reports')} />
          </fieldset>
          <CheckboxField name="active" label={t('common.active')} className="sm:col-span-2" />
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={save.isPending}>
            <Save aria-hidden="true" />
            {plan ? t('common.save') : t('billing.createPlan')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

export function PlanFormSheet({
  plan,
  open,
  onOpenChange,
}: {
  plan: Plan | null
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="2xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{plan ? t('billing.editPlan') : t('billing.newPlan')}</SheetTitle>
          <SheetDescription>{t('billing.planFormDescription')}</SheetDescription>
        </SheetHeader>
        {open ? <PlanForm key={plan?.id ?? 'new'} plan={plan} onDone={() => onOpenChange(false)} /> : null}
      </SheetContent>
    </Sheet>
  )
}
