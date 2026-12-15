import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Plus, Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { CheckboxField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { emptyToUndefined, MONEY_PATTERN, moneyInput, parseDecimal } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { catalogApi, catalogKeys, type AddonGroup } from '../api/catalog-api'

interface AddonForm {
  name: string
  description: string
  minSelect: string
  maxSelect: string
  options: Array<{ id?: string; name: string; price: string; active: boolean }>
}

const FIELDS = ['name', 'description', 'minSelect', 'maxSelect', 'options'] as const

function toForm(group: AddonGroup | undefined): AddonForm {
  return {
    name: group?.name ?? '',
    description: group?.description ?? '',
    minSelect: group ? String(group.minSelect) : '0',
    maxSelect: group ? String(group.maxSelect) : '1',
    options: group?.options.map((option) => ({
      id: option.id,
      name: option.name,
      price: moneyInput(option.price),
      active: option.active,
    })) ?? [{ name: '', price: '0.00', active: true }],
  }
}

function AddonFormContent({ group, onDone }: { group?: AddonGroup; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z
    .object({
      name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
      description: z.string().max(255, t('validation.maxLength', { count: 255 })),
      minSelect: z.string().regex(/^\d{1,2}$/, t('catalog.validation.integer')),
      maxSelect: z.string().regex(/^\d{1,2}$/, t('catalog.validation.integer')),
      options: z
        .array(
          z.object({
            id: z.string().optional(),
            name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
            price: z.string().regex(MONEY_PATTERN, t('catalog.validation.money')),
            active: z.boolean(),
          }),
        )
        .min(1, t('catalog.addons.optionsRequired')),
    })
    .superRefine((values, ctx) => {
      const min = Number(values.minSelect)
      const max = Number(values.maxSelect)
      if (max < 1) ctx.addIssue({ code: 'custom', path: ['maxSelect'], message: t('catalog.validation.maxSelect') })
      if (min > max) ctx.addIssue({ code: 'custom', path: ['minSelect'], message: t('catalog.validation.minMax') })
    })

  const form = useForm<AddonForm>({ resolver: zodResolver(schema), defaultValues: toForm(group) })
  const options = useFieldArray({ control: form.control, name: 'options' })
  const save = useMutation({
    mutationFn: (values: AddonForm) => {
      const payload = {
        name: values.name.trim(),
        description: emptyToUndefined(values.description),
        minSelect: Number(values.minSelect),
        maxSelect: Number(values.maxSelect),
        options: values.options.map((option) => ({
          id: option.id,
          name: option.name.trim(),
          price: parseDecimal(option.price) ?? '0',
          active: option.active,
        })),
      }
      return group
        ? catalogApi.updateAddonGroup(group.id, { ...payload, version: group.version })
        : catalogApi.createAddonGroup(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: catalogKeys.addons })
      toast.success(group ? t('catalog.addons.updated') : t('catalog.addons.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <TextareaField name="description" label={t('common.description')} />
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField name="minSelect" label={t('catalog.addons.minSelect')} inputMode="numeric" />
            <TextField name="maxSelect" label={t('catalog.addons.maxSelect')} inputMode="numeric" />
          </div>
          <div className="grid gap-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-medium">{t('catalog.addons.options')}</h3>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => options.append({ name: '', price: '0.00', active: true })}
              >
                <Plus aria-hidden="true" />
                {t('catalog.addons.addOption')}
              </Button>
            </div>
            {options.fields.map((field, index) => (
              <div key={field.id} className="grid gap-3 rounded-lg border p-3">
                <TextField name={`options.${index}.name`} label={t('common.name')} />
                <TextField name={`options.${index}.price`} label={t('catalog.price')} mask="money" />
                <div className="flex items-center justify-between">
                  <CheckboxField name={`options.${index}.active`} label={t('common.active')} />
                  {options.fields.length > 1 && (
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => options.remove(index)}
                      aria-label={t('common.remove')}
                    >
                      <Trash2 aria-hidden="true" />
                      {t('common.remove')}
                    </Button>
                  )}
                </div>
              </div>
            ))}
          </div>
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

export function AddonFormSheet({
  open,
  onOpenChange,
  group,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  group?: AddonGroup
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{group ? t('catalog.addons.editTitle') : t('catalog.addons.createTitle')}</SheetTitle>
          <SheetDescription>{t('catalog.addons.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <AddonFormContent key={group?.id ?? 'new'} group={group} onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}
