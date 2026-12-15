import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { DateField, SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { VariantPicker } from '@/features/catalog/components/variant-picker'
import { emptyToUndefined, parseDecimal, QUANTITY_PATTERN, MONEY_PATTERN } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { inventoryApi, STOCK_REASONS, type ManualStockReason } from '../api/inventory-api'

interface MovementForm {
  variantId: string
  displayName: string
  reason: ManualStockReason
  quantity: string
  unitCost: string
  lotCode: string
  expiryDate: string
  notes: string
}

const FIELDS = ['variantId', 'reason', 'quantity', 'unitCost', 'lotCode', 'expiryDate', 'notes'] as const

export function MovementSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('inventory.movements.createTitle')}</SheetTitle>
          <SheetDescription>{t('inventory.movements.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <MovementFormContent onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function MovementFormContent({ onDone }: { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    variantId: z.string().min(1, t('validation.required')),
    displayName: z.string(),
    reason: z.enum(STOCK_REASONS),
    quantity: z.string().regex(QUANTITY_PATTERN, t('inventory.validation.quantity')),
    unitCost: z.string().refine((v) => !v || MONEY_PATTERN.test(v), t('inventory.validation.money')),
    lotCode: z.string().max(40),
    expiryDate: z.string(),
    notes: z.string().max(255),
  })
  const form = useForm<MovementForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      variantId: '',
      displayName: '',
      reason: 'PURCHASE',
      quantity: '',
      unitCost: '',
      lotCode: '',
      expiryDate: '',
      notes: '',
    },
  })
  const save = useMutation({
    mutationFn: (values: MovementForm) =>
      inventoryApi.createMovement({
        variantId: values.variantId,
        reason: values.reason,
        quantity: parseDecimal(values.quantity) ?? '0',
        unitCost: parseDecimal(values.unitCost),
        lotCode: emptyToUndefined(values.lotCode),
        expiryDate: emptyToUndefined(values.expiryDate),
        notes: emptyToUndefined(values.notes),
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['stock'] })
      toast.success(t('inventory.movements.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          {form.watch('displayName') ? (
            <p className="text-sm font-medium">{form.watch('displayName')}</p>
          ) : (
            <VariantPicker
              label={t('inventory.variant')}
              type={null}
              trackStock
              onSelect={(option) => {
                form.setValue('variantId', option.variantId)
                form.setValue('displayName', option.displayName)
              }}
            />
          )}
          <SelectField
            name="reason"
            label={t('inventory.reason')}
            options={STOCK_REASONS.map((reason) => ({ value: reason, label: t(`inventory.reasons.${reason}`) }))}
          />
          <TextField name="quantity" label={t('inventory.quantity')} mask="quantity" />
          <TextField name="unitCost" label={t('inventory.unitCost')} mask="money" />
          <TextField name="lotCode" label={t('inventory.lotCode')} />
          <DateField name="expiryDate" label={t('inventory.expiryDate')} />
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
