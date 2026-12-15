import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Form } from '@/components/ui/form'
import { DateField, SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useCurrentUser } from '@/features/auth/hooks/use-current-user'
import { emptyToUndefined, MONEY_PATTERN, moneyInput, parseDecimal } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import {
  catalogApi,
  catalogKeys,
  DAYS_OF_WEEK,
  DISCOUNT_TYPES,
  type DiscountType,
  type PriceRule,
  type TargetKind,
  type WeekDay,
} from '../api/catalog-api'
import { VariantPicker } from './variant-picker'

interface TargetRow {
  kind: TargetKind
  id: string
  name: string
}

interface PromotionForm {
  name: string
  description: string
  discountType: DiscountType
  discountValue: string
  startDate: string
  endDate: string
  daysOfWeek: WeekDay[]
  startTime: string
  endTime: string
  allStores: boolean
  storeIds: string[]
  targets: TargetRow[]
}

const FIELDS = [
  'name',
  'description',
  'discountType',
  'discountValue',
  'startDate',
  'endDate',
  'daysOfWeek',
  'startTime',
  'endTime',
  'storeIds',
  'targets',
] as const

function toForm(rule: PriceRule | undefined, defaultStoreId: string | undefined, isOwner: boolean): PromotionForm {
  return {
    name: rule?.name ?? '',
    description: rule?.description ?? '',
    discountType: rule?.discountType ?? 'PERCENT',
    discountValue: moneyInput(rule?.discountValue),
    startDate: rule?.startDate ?? '',
    endDate: rule?.endDate ?? '',
    daysOfWeek: rule?.daysOfWeek ?? [],
    startTime: rule?.startTime?.slice(0, 5) ?? '',
    endTime: rule?.endTime?.slice(0, 5) ?? '',
    allStores: rule ? rule.allStores : isOwner,
    storeIds: rule ? rule.stores.map((store) => store.id) : defaultStoreId && !isOwner ? [defaultStoreId] : [],
    targets: rule?.targets.map((target) => ({ kind: target.kind, id: target.id, name: target.name ?? target.id })) ?? [],
  }
}

function PromotionFormContent({ rule, onDone }: { rule?: PriceRule; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { data: me } = useCurrentUser()
  const isOwner = me?.roles.includes('OWNER') ?? false
  const stores = me?.stores ?? []
  const categories = useQuery({ queryKey: catalogKeys.categories, queryFn: catalogApi.listCategories, staleTime: 60_000 })

  const schema = z
    .object({
      name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
      description: z.string().max(255, t('validation.maxLength', { count: 255 })),
      discountType: z.enum(['PERCENT', 'AMOUNT', 'FIXED_PRICE']),
      discountValue: z.string().regex(MONEY_PATTERN, t('catalog.validation.money')),
      startDate: z.string(),
      endDate: z.string(),
      daysOfWeek: z.array(z.enum(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'])),
      startTime: z.string(),
      endTime: z.string(),
      allStores: z.boolean(),
      storeIds: z.array(z.string()),
      targets: z
        .array(z.object({ kind: z.enum(['PRODUCT', 'VARIANT', 'CATEGORY']), id: z.string(), name: z.string() }))
        .min(1, t('catalog.promotions.targetsRequired')),
    })
    .superRefine((values, ctx) => {
      if ((values.startTime && !values.endTime) || (!values.startTime && values.endTime)) {
        ctx.addIssue({ code: 'custom', path: ['endTime'], message: t('catalog.promotions.timePair') })
      }
      if (!isOwner && !values.allStores && values.storeIds.length === 0) {
        ctx.addIssue({ code: 'custom', path: ['storeIds'], message: t('catalog.promotions.storesRequired') })
      }
    })

  const form = useForm<PromotionForm>({
    resolver: zodResolver(schema),
    defaultValues: toForm(rule, me?.stores[0]?.id, isOwner),
  })
  const targets = useFieldArray({ control: form.control, name: 'targets' })
  const allStores = form.watch('allStores')
  const selectedStores = form.watch('storeIds')
  const selectedDays = form.watch('daysOfWeek')

  const save = useMutation({
    mutationFn: (values: PromotionForm) => {
      const payload = {
        name: values.name.trim(),
        description: emptyToUndefined(values.description),
        discountType: values.discountType,
        discountValue: parseDecimal(values.discountValue) ?? '0',
        startDate: emptyToUndefined(values.startDate),
        endDate: emptyToUndefined(values.endDate),
        daysOfWeek: values.daysOfWeek,
        startTime: emptyToUndefined(values.startTime),
        endTime: emptyToUndefined(values.endTime),
        targets: values.targets.map((target) => ({ kind: target.kind, id: target.id })),
        storeIds: values.allStores && isOwner ? [] : values.storeIds,
        version: rule?.version,
      }
      return rule ? catalogApi.updatePriceRule(rule.id, payload) : catalogApi.createPriceRule(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['catalog', 'price-rules'] })
      toast.success(rule ? t('catalog.promotions.updated') : t('catalog.promotions.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  const toggleDay = (day: WeekDay, checked: boolean) => {
    const current = form.getValues('daysOfWeek')
    form.setValue('daysOfWeek', checked ? [...current, day] : current.filter((item) => item !== day))
  }

  const toggleStore = (id: string, checked: boolean) => {
    const current = form.getValues('storeIds')
    form.setValue('storeIds', checked ? [...current, id] : current.filter((item) => item !== id))
  }

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <TextareaField name="description" label={t('common.description')} />
          <div className="grid gap-4 sm:grid-cols-2">
            <SelectField
              name="discountType"
              label={t('catalog.promotions.discountType')}
              options={DISCOUNT_TYPES.map((type) => ({ value: type, label: t(`catalog.discountTypes.${type}`) }))}
            />
            <TextField
              name="discountValue"
              label={t('catalog.promotions.discountValue')}
              mask="money"
              currency={form.watch('discountType') !== 'PERCENT'}
            />
            <DateField name="startDate" label={t('catalog.promotions.startDate')} />
            <DateField name="endDate" label={t('catalog.promotions.endDate')} />
            <TextField name="startTime" label={t('catalog.promotions.startTime')} type="time" />
            <TextField name="endTime" label={t('catalog.promotions.endTime')} type="time" />
          </div>
          <fieldset className="grid gap-2">
            <legend className="text-sm font-medium">{t('catalog.promotions.days')}</legend>
            <p className="text-xs text-muted-foreground">{t('catalog.promotions.daysHint')}</p>
            <div className="flex flex-wrap gap-3">
              {DAYS_OF_WEEK.map((day) => (
                <label key={day} className="flex items-center gap-2 text-sm">
                  <Checkbox checked={selectedDays.includes(day)} onCheckedChange={(checked) => toggleDay(day, checked === true)} />
                  {t(`catalog.days.${day}`)}
                </label>
              ))}
            </div>
          </fieldset>
          <fieldset className="grid gap-2">
            <legend className="text-sm font-medium">{t('catalog.promotions.stores')}</legend>
            {isOwner && (
              <label className="flex items-center gap-2 text-sm">
                <Checkbox checked={allStores} onCheckedChange={(checked) => form.setValue('allStores', checked === true)} />
                {t('catalog.promotions.allStores')}
              </label>
            )}
            {(!allStores || !isOwner) &&
              stores.map((store) => (
                <label key={store.id} className="flex items-center gap-2 text-sm">
                  <Checkbox checked={selectedStores.includes(store.id)} onCheckedChange={(checked) => toggleStore(store.id, checked === true)} />
                  {store.name}
                </label>
              ))}
          </fieldset>
          <section className="grid gap-3">
            <h3 className="text-sm font-medium">{t('catalog.promotions.targets')}</h3>
            <VariantPicker
              label={t('catalog.promotions.addVariant')}
              excludeVariantIds={targets.fields.filter((item) => item.kind === 'VARIANT').map((item) => item.id)}
              onSelect={(option) =>
                targets.append({ kind: 'VARIANT', id: option.variantId, name: option.displayName })
              }
            />
            <div className="grid gap-2">
              <Label htmlFor="promo-category">{t('catalog.promotions.addCategory')}</Label>
              <NativeSelect
                id="promo-category"
                defaultValue=""
                onChange={(event) => {
                  const id = event.target.value
                  const category = categories.data?.find((item) => item.id === id)
                  if (category) targets.append({ kind: 'CATEGORY', id: category.id, name: category.name })
                  event.target.value = ''
                }}
              >
                <option value="">{t('common.select')}</option>
                {(categories.data ?? []).map((category) => (
                  <option key={category.id} value={category.id}>
                    {category.name}
                  </option>
                ))}
              </NativeSelect>
            </div>
            {targets.fields.map((field, index) => (
              <div key={field.id} className="flex items-center justify-between rounded-lg border px-3 py-2 text-sm">
                <span>
                  {t(`catalog.targetKinds.${field.kind}`)}: {field.name}
                </span>
                <Button type="button" variant="ghost" size="icon-sm" onClick={() => targets.remove(index)} aria-label={t('common.remove')}>
                  <Trash2 aria-hidden="true" />
                </Button>
              </div>
            ))}
          </section>
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={save.isPending}>
            <Save aria-hidden="true" />
            {t('common.save')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

export function PromotionFormSheet({
  open,
  onOpenChange,
  rule,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  rule?: PriceRule
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{rule ? t('catalog.promotions.editTitle') : t('catalog.promotions.createTitle')}</SheetTitle>
          <SheetDescription>{t('catalog.promotions.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <PromotionFormContent key={rule?.id ?? 'new'} rule={rule} onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}
