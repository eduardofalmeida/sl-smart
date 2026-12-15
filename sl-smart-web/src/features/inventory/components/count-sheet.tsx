import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { VariantPicker } from '@/features/catalog/components/variant-picker'
import { parseDecimal, QUANTITY_PATTERN } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { inventoryApi } from '../api/inventory-api'

interface CountForm {
  notes: string
  items: Array<{ variantId: string; name: string; countedQuantity: string }>
}

const FIELDS = ['notes', 'items'] as const

export function CountSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('inventory.counts.createTitle')}</SheetTitle>
          <SheetDescription>{t('inventory.counts.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <CountFormContent onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function CountFormContent({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    notes: z.string().max(255),
    items: z
      .array(
        z.object({
          variantId: z.string(),
          name: z.string(),
          countedQuantity: z.string().regex(QUANTITY_PATTERN, t('inventory.validation.quantity')),
        }),
      )
      .min(1, t('inventory.itemsRequired')),
  })
  const form = useForm<CountForm>({ resolver: zodResolver(schema), defaultValues: { notes: '', items: [] } })
  const items = useFieldArray({ control: form.control, name: 'items' })
  const save = useMutation({
    mutationFn: (values: CountForm) =>
      inventoryApi.createCount({
        notes: values.notes.trim() || undefined,
        items: values.items.map((item) => ({
          variantId: item.variantId,
          countedQuantity: parseDecimal(item.countedQuantity) ?? '0',
        })),
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['stock'] })
      toast.success(t('inventory.counts.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <VariantPicker
            label={t('inventory.counts.addItem')}
            type={null}
            trackStock
            excludeVariantIds={items.fields.map((item) => item.variantId)}
            onSelect={(option) =>
              items.append({ variantId: option.variantId, name: option.displayName, countedQuantity: '0' })
            }
          />
          {items.fields.map((field, index) => (
            <div key={field.id} className="flex items-end gap-3">
              <p className="flex-1 text-sm">{field.name}</p>
              <TextField
                name={`items.${index}.countedQuantity`}
                label={t('inventory.counts.counted')}
                className="w-28"
                mask="quantity"
              />
              <Button type="button" variant="ghost" size="icon-sm" onClick={() => items.remove(index)} aria-label={t('common.remove')}>
                <Trash2 aria-hidden="true" />
              </Button>
            </div>
          ))}
          <TextareaField name="notes" label={t('inventory.notes')} />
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
