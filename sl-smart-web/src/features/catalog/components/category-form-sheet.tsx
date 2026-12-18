import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { CheckboxField, SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { KitchenStationField } from '@/features/dining/components/kitchen-station-field'
import { stationFormValue, stationPayload } from '@/features/dining/components/kitchen-station-value'
import { emptyToUndefined } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { catalogApi, catalogKeys, type Category } from '../api/catalog-api'

interface CategoryForm {
  name: string
  parentId: string
  description: string
  sortOrder: string
  kitchenStationCode: string
  serviceFeeExempt: boolean
}

const FIELDS = ['name', 'parentId', 'description', 'sortOrder', 'kitchenStationCode', 'serviceFeeExempt'] as const
const NONE = '__none__'

interface CategoryFormSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  category?: Category
  parents: Category[]
}

function toForm(category: Category | undefined): CategoryForm {
  return {
    name: category?.name ?? '',
    parentId: category?.parentId ?? NONE,
    description: category?.description ?? '',
    sortOrder: category ? String(category.sortOrder) : '0',
    kitchenStationCode: stationFormValue(category?.kitchenStationCode),
    serviceFeeExempt: category?.serviceFeeExempt ?? false,
  }
}

function CategoryFormContent({
  category,
  parents,
  onDone,
}: {
  category?: Category
  parents: Category[]
  onDone: () => void
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
    parentId: z.string(),
    description: z.string().max(255, t('validation.maxLength', { count: 255 })),
    sortOrder: z.string().regex(/^\d{1,4}$/, t('catalog.validation.sortOrder')),
    kitchenStationCode: z.string(),
    serviceFeeExempt: z.boolean(),
  })
  const form = useForm<CategoryForm>({ resolver: zodResolver(schema), defaultValues: toForm(category) })
  const save = useMutation({
    mutationFn: (values: CategoryForm) => {
      const payload = {
        name: values.name.trim(),
        parentId: values.parentId === NONE ? undefined : values.parentId,
        description: emptyToUndefined(values.description),
        sortOrder: Number(values.sortOrder),
        kitchenStationCode: stationPayload(values.kitchenStationCode),
        serviceFeeExempt: values.serviceFeeExempt,
      }
      return category
        ? catalogApi.updateCategory(category.id, { ...payload, version: category.version })
        : catalogApi.createCategory(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: catalogKeys.categories })
      toast.success(category ? t('catalog.categories.updated') : t('catalog.categories.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })
  const parentOptions = [
    { value: NONE, label: t('catalog.categories.noParent') },
    ...parents
      .filter((parent) => !parent.parentId && parent.id !== category?.id)
      .map((parent) => ({ value: parent.id, label: parent.name })),
  ]

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <SelectField
            name="parentId"
            label={t('catalog.categories.parent')}
            options={parentOptions}
            description={t('catalog.categories.parentHint')}
          />
          <TextField name="sortOrder" label={t('catalog.sortOrder')} inputMode="numeric" />
          <KitchenStationField
            name="kitchenStationCode"
            label={t('kitchen.stationField')}
            inheritLabel={t('kitchen.categoryInherit')}
            current={category?.kitchenStationCode}
          />
          <CheckboxField
            name="serviceFeeExempt"
            label={t('dining.serviceFee.exempt')}
            description={t('dining.serviceFee.categoryExemptHint')}
          />
          <TextareaField name="description" label={t('common.description')} />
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

export function CategoryFormSheet({ open, onOpenChange, category, parents }: CategoryFormSheetProps) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{category ? t('catalog.categories.editTitle') : t('catalog.categories.createTitle')}</SheetTitle>
          <SheetDescription>{t('catalog.categories.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && (
          <CategoryFormContent
            key={category?.id ?? 'new'}
            category={category}
            parents={parents}
            onDone={() => onOpenChange(false)}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}
