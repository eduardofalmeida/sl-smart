import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useCurrentUser } from '@/features/auth/hooks/use-current-user'
import { VariantPicker } from '@/features/catalog/components/variant-picker'
import { parseDecimal, QUANTITY_PATTERN } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { useSessionStore } from '@/stores/session-store'
import { inventoryApi } from '../api/inventory-api'

interface TransferForm {
  destinationStoreId: string
  notes: string
  items: Array<{ variantId: string; name: string; quantity: string }>
}

const FIELDS = ['destinationStoreId', 'notes', 'items'] as const

export function TransferSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('inventory.transfers.createTitle')}</SheetTitle>
          <SheetDescription>{t('inventory.transfers.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <TransferFormContent onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function TransferFormContent({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { data: user } = useCurrentUser()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const schema = z.object({
    destinationStoreId: z.string().min(1, t('validation.required')),
    notes: z.string().max(255),
    items: z
      .array(
        z.object({
          variantId: z.string(),
          name: z.string(),
          quantity: z.string().regex(QUANTITY_PATTERN, t('inventory.validation.quantity')),
        }),
      )
      .min(1, t('inventory.itemsRequired')),
  })
  const form = useForm<TransferForm>({
    resolver: zodResolver(schema),
    defaultValues: { destinationStoreId: '', notes: '', items: [] },
  })
  const items = useFieldArray({ control: form.control, name: 'items' })
  const destinations = (user?.stores ?? []).filter((store) => store.id !== activeStoreId && store.active)
  const save = useMutation({
    mutationFn: (values: TransferForm) =>
      inventoryApi.createTransfer({
        destinationStoreId: values.destinationStoreId,
        notes: values.notes.trim() || undefined,
        items: values.items.map((item) => ({ variantId: item.variantId, quantity: parseDecimal(item.quantity) ?? '0' })),
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['stock'] })
      toast.success(t('inventory.transfers.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <SelectField
            name="destinationStoreId"
            label={t('inventory.transfers.destination')}
            options={destinations.map((store) => ({ value: store.id, label: store.name }))}
          />
          <VariantPicker
            label={t('inventory.transfers.addItem')}
            type={null}
            trackStock
            excludeVariantIds={items.fields.map((item) => item.variantId)}
            onSelect={(option) => items.append({ variantId: option.variantId, name: option.displayName, quantity: '1' })}
          />
          {items.fields.map((field, index) => (
            <div key={field.id} className="flex items-end gap-3">
              <p className="flex-1 text-sm">{field.name}</p>
              <TextField name={`items.${index}.quantity`} label={t('inventory.quantity')} className="w-28" mask="quantity" />
              <Button type="button" variant="ghost" size="icon-sm" onClick={() => items.remove(index)} aria-label={t('common.remove')}>
                <Trash2 aria-hidden="true" />
              </Button>
            </div>
          ))}
          {items.fields.length === 0 && (
            <p className="text-sm text-muted-foreground">{t('inventory.itemsHint')}</p>
          )}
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
