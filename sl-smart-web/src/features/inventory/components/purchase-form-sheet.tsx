import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { CheckboxField, DateField, SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { VariantPicker } from '@/features/catalog/components/variant-picker'
import { MONEY_PATTERN, parseDecimal, QUANTITY_PATTERN } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { inventoryApi, inventoryKeys } from '../api/inventory-api'

interface PurchaseForm {
  supplierId: string
  expectedDate: string
  notes: string
  items: Array<{ variantId: string; name: string; quantity: string; unitCost: string; packaged: boolean }>
}

const FIELDS = ['supplierId', 'expectedDate', 'notes', 'items'] as const

export function PurchaseFormSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('inventory.purchases.createTitle')}</SheetTitle>
          <SheetDescription>{t('inventory.purchases.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <PurchaseFormContent onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function PurchaseFormContent({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const suppliers = useQuery({
    queryKey: inventoryKeys.suppliers('', 'true', { page: 0, size: 100 }),
    queryFn: () => inventoryApi.listSuppliers(undefined, true, { page: 0, size: 100 }),
  })
  const schema = z.object({
    supplierId: z.string().min(1, t('validation.required')),
    expectedDate: z.string(),
    notes: z.string().max(255),
    items: z
      .array(
        z.object({
          variantId: z.string(),
          name: z.string(),
          quantity: z.string().regex(QUANTITY_PATTERN, t('inventory.validation.quantity')),
          unitCost: z.string().regex(MONEY_PATTERN, t('inventory.validation.money')),
          packaged: z.boolean(),
        }),
      )
      .min(1, t('inventory.itemsRequired')),
  })
  const form = useForm<PurchaseForm>({
    resolver: zodResolver(schema),
    defaultValues: { supplierId: '', expectedDate: '', notes: '', items: [] },
  })
  const items = useFieldArray({ control: form.control, name: 'items' })
  const save = useMutation({
    mutationFn: (values: PurchaseForm) =>
      inventoryApi.createPurchase({
        supplierId: values.supplierId,
        expectedDate: values.expectedDate || undefined,
        notes: values.notes.trim() || undefined,
        items: values.items.map((item) => ({
          variantId: item.variantId,
          quantity: parseDecimal(item.quantity) ?? '0',
          unitCost: parseDecimal(item.unitCost) ?? '0',
          packaged: item.packaged || undefined,
        })),
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['purchases'] })
      toast.success(t('inventory.purchases.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <SelectField
            name="supplierId"
            label={t('inventory.purchases.supplier')}
            options={(suppliers.data?.content ?? []).map((supplier) => ({ value: supplier.id, label: supplier.name }))}
          />
          <DateField name="expectedDate" label={t('inventory.purchases.expectedDate')} />
          <VariantPicker
            label={t('inventory.purchases.addItem')}
            type={null}
            trackStock
            excludeVariantIds={items.fields.map((item) => item.variantId)}
            onSelect={(option) =>
              items.append({
                variantId: option.variantId,
                name: option.displayName,
                quantity: '1',
                unitCost: option.costPrice != null ? String(option.costPrice) : '',
                packaged: false,
              })
            }
          />
          {items.fields.map((field, index) => (
            <div key={field.id} className="grid gap-2 rounded-lg border p-3">
              <p className="truncate text-sm font-medium">{field.name}</p>
              <div className="grid grid-cols-[1fr_1fr_auto] items-end gap-2">
                <TextField name={`items.${index}.quantity`} label={t('inventory.quantity')} mask="quantity" />
                <TextField name={`items.${index}.unitCost`} label={t('inventory.unitCost')} mask="money" />
                <Button type="button" variant="ghost" size="icon" className="size-11" onClick={() => items.remove(index)} aria-label={t('common.remove')}>
                  <Trash2 aria-hidden="true" />
                </Button>
              </div>
              <CheckboxField
                name={`items.${index}.packaged`}
                label={t('inventory.purchases.packaged')}
                description={t('inventory.purchases.packagedHint')}
              />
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
