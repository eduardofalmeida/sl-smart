import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { TextareaField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { emptyToUndefined } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { inventoryApi, type Supplier } from '../api/inventory-api'

interface SupplierForm {
  name: string
  tradeName: string
  document: string
  email: string
  phone: string
  notes: string
}

const FIELDS = ['name', 'tradeName', 'document', 'email', 'phone', 'notes'] as const

export function SupplierFormSheet({
  open,
  onOpenChange,
  supplier,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  supplier?: Supplier
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{supplier ? t('inventory.suppliers.editTitle') : t('inventory.suppliers.createTitle')}</SheetTitle>
          <SheetDescription>{t('inventory.suppliers.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <SupplierFormContent key={supplier?.id ?? 'new'} supplier={supplier} onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}

function SupplierFormContent({ supplier, onDone }: { supplier?: Supplier; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    name: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    tradeName: z.string().max(120),
    document: z.string().max(18),
    email: z.string().max(254),
    phone: z.string().max(20),
    notes: z.string().max(255),
  })
  const form = useForm<SupplierForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: supplier?.name ?? '',
      tradeName: supplier?.tradeName ?? '',
      document: supplier?.document ?? '',
      email: supplier?.email ?? '',
      phone: supplier?.phone ?? '',
      notes: supplier?.notes ?? '',
    },
  })
  const save = useMutation({
    mutationFn: (values: SupplierForm) => {
      const payload = {
        name: values.name.trim(),
        tradeName: emptyToUndefined(values.tradeName),
        document: emptyToUndefined(values.document),
        email: emptyToUndefined(values.email),
        phone: emptyToUndefined(values.phone),
        notes: emptyToUndefined(values.notes),
      }
      return supplier
        ? inventoryApi.updateSupplier(supplier.id, { ...payload, version: supplier.version })
        : inventoryApi.createSupplier(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['suppliers'] })
      toast.success(supplier ? t('inventory.suppliers.updated') : t('inventory.suppliers.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <TextField name="tradeName" label={t('company.tradeName')} />
          <TextField name="document" label={t('company.document')} mask="document" />
          <TextField name="email" label={t('common.email')} type="email" />
          <TextField name="phone" label={t('common.phone')} mask="phone" type="tel" />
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
