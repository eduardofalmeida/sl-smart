import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { PURCHASE_UNITS } from '@/features/catalog/units'
import { formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { toastApiError } from '@/lib/toast-api-error'
import { inventoryApi, inventoryKeys, type VariantSupplier } from '../api/inventory-api'

interface Row {
  key: string
  supplierId: string
  supplierCode: string
  purchaseUnit: string
  purchaseFactor: string
  leadTimeDays: string
  lastCost?: string
}

function toRow(link: VariantSupplier): Row {
  return {
    key: link.id,
    supplierId: link.supplierId,
    supplierCode: link.supplierCode ?? '',
    purchaseUnit: link.purchaseUnit ?? '',
    purchaseFactor: link.purchaseFactor != null ? maskDecimal(String(link.purchaseFactor), 3) : '',
    leadTimeDays: link.leadTimeDays != null ? String(link.leadTimeDays) : '',
    lastCost: link.lastCost,
  }
}

/** Fornecedores de uma variação: preferido, código no fornecedor, embalagem e prazo (D-127). */
export function VariantSuppliersDialog({
  variant,
  onOpenChange,
}: {
  variant: { variantId: string; name: string } | null
  onOpenChange: (open: boolean) => void
}) {
  const { t } = useTranslation()
  const links = useQuery({
    queryKey: inventoryKeys.variantSuppliers(variant?.variantId ?? ''),
    queryFn: () => inventoryApi.variantSuppliers(variant?.variantId ?? ''),
    enabled: Boolean(variant),
  })
  return (
    <Dialog open={Boolean(variant)} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{t('inventory.variantSuppliers.title', { name: variant?.name ?? '' })}</DialogTitle>
          <DialogDescription>{t('inventory.variantSuppliers.description')}</DialogDescription>
        </DialogHeader>
        {links.isError ? <QueryError error={links.error} onRetry={() => void links.refetch()} /> : null}
        {links.isPending && variant ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {variant && links.data ? (
          <LinksForm key={variant.variantId} variantId={variant.variantId} current={links.data} onDone={() => onOpenChange(false)} />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function LinksForm({ variantId, current, onDone }: { variantId: string; current: VariantSupplier[]; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const idPrefix = React.useId()
  const [rows, setRows] = React.useState<Row[]>(current.map(toRow))
  const [preferred, setPreferred] = React.useState(current.find((link) => link.preferred)?.supplierId ?? '')
  const suppliers = useQuery({
    queryKey: inventoryKeys.suppliers('', 'true', { page: 0, size: 100 }),
    queryFn: () => inventoryApi.listSuppliers(undefined, true, { page: 0, size: 100 }),
  })
  const options = suppliers.data?.content ?? []
  const update = (key: string, patch: Partial<Row>) =>
    setRows((list) => list.map((row) => (row.key === key ? { ...row, ...patch } : row)))
  const save = useMutation({
    mutationFn: () =>
      inventoryApi.saveVariantSuppliers(
        variantId,
        rows
          .filter((row) => row.supplierId)
          .map((row) => ({
            supplierId: row.supplierId,
            preferred: row.supplierId === preferred,
            supplierCode: row.supplierCode.trim() || undefined,
            purchaseUnit: row.purchaseUnit && parseDecimal(row.purchaseFactor) ? row.purchaseUnit : undefined,
            purchaseFactor: row.purchaseUnit ? parseDecimal(row.purchaseFactor) : undefined,
            leadTimeDays: row.leadTimeDays.trim() ? Number(row.leadTimeDays) : undefined,
          })),
      ),
    onSuccess: async (saved) => {
      queryClient.setQueryData(inventoryKeys.variantSuppliers(variantId), saved)
      await queryClient.invalidateQueries({ queryKey: ['insights', 'replenishment'] })
      toast.success(t('inventory.variantSuppliers.saved'))
      onDone()
    },
    onError: (error) => toastApiError(error),
  })
  const chosen = new Set(rows.map((row) => row.supplierId))

  return (
    <>
      <RadioGroup value={preferred} onValueChange={setPreferred} aria-label={t('inventory.variantSuppliers.preferred')} className="grid gap-3">
        {rows.length === 0 ? <p className="text-sm text-muted-foreground">{t('inventory.variantSuppliers.empty')}</p> : null}
        {rows.map((row, index) => {
          const id = `${idPrefix}-${index}`
          return (
            <div key={row.key} className="grid gap-3 rounded-lg border p-3 sm:grid-cols-2">
              <div className="grid gap-1.5 sm:col-span-2">
                <Label htmlFor={`${id}-supplier`}>{t('inventory.purchases.supplier')}</Label>
                <NativeSelect
                  id={`${id}-supplier`}
                  value={row.supplierId}
                  onChange={(event) => update(row.key, { supplierId: event.target.value })}
                >
                  <option value="">{t('common.select')}</option>
                  {options
                    .filter((supplier) => supplier.id === row.supplierId || !chosen.has(supplier.id))
                    .map((supplier) => (
                      <option key={supplier.id} value={supplier.id}>{supplier.name}</option>
                    ))}
                  {row.supplierId && !options.some((supplier) => supplier.id === row.supplierId) ? (
                    <option value={row.supplierId}>{current.find((link) => link.supplierId === row.supplierId)?.supplierName ?? row.supplierId}</option>
                  ) : null}
                </NativeSelect>
              </div>
              <div className="grid gap-1.5">
                <Label htmlFor={`${id}-code`}>{t('inventory.variantSuppliers.code')}</Label>
                <Input id={`${id}-code`} value={row.supplierCode} maxLength={60} onChange={(event) => update(row.key, { supplierCode: event.target.value })} />
              </div>
              <div className="grid gap-1.5">
                <Label htmlFor={`${id}-lead`}>{t('inventory.variantSuppliers.leadTime')}</Label>
                <Input
                  id={`${id}-lead`}
                  inputMode="numeric"
                  value={row.leadTimeDays}
                  onChange={(event) => update(row.key, { leadTimeDays: event.target.value.replace(/\D/g, '').slice(0, 3) })}
                />
              </div>
              <div className="grid gap-1.5">
                <Label htmlFor={`${id}-unit`}>{t('catalog.products.purchaseUnit')}</Label>
                <NativeSelect id={`${id}-unit`} value={row.purchaseUnit} onChange={(event) => update(row.key, { purchaseUnit: event.target.value })}>
                  <option value="">{t('catalog.products.noPackaging')}</option>
                  {PURCHASE_UNITS.map((unit) => (
                    <option key={unit} value={unit}>{t(`catalog.units.${unit}`)}</option>
                  ))}
                </NativeSelect>
              </div>
              {row.purchaseUnit ? (
                <div className="grid gap-1.5">
                  <Label htmlFor={`${id}-factor`}>
                    {t('catalog.products.purchaseFactor', { unit: t(`catalog.units.${row.purchaseUnit}`).toLowerCase() })}
                  </Label>
                  <Input
                    id={`${id}-factor`}
                    inputMode="decimal"
                    value={row.purchaseFactor}
                    onChange={(event) => update(row.key, { purchaseFactor: maskDecimal(event.target.value, 3) })}
                  />
                </div>
              ) : null}
              <div className="flex items-center justify-between gap-3 sm:col-span-2">
                <div className="flex items-center gap-2">
                  <RadioGroupItem value={row.supplierId} id={`${id}-preferred`} disabled={!row.supplierId} />
                  <Label htmlFor={`${id}-preferred`} className="font-normal">{t('inventory.variantSuppliers.preferred')}</Label>
                  {row.lastCost != null ? (
                    <span className="text-sm text-muted-foreground">
                      · {t('inventory.variantSuppliers.lastCost', { cost: formatMoney(row.lastCost) })}
                    </span>
                  ) : null}
                </div>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon-sm"
                  aria-label={t('common.remove')}
                  onClick={() => setRows((list) => list.filter((item) => item.key !== row.key))}
                >
                  <Trash2 aria-hidden="true" />
                </Button>
              </div>
            </div>
          )
        })}
      </RadioGroup>
      <Button
        type="button"
        variant="outline"
        className="justify-self-start"
        onClick={() =>
          setRows((list) => [
            ...list,
            { key: crypto.randomUUID(), supplierId: '', supplierCode: '', purchaseUnit: '', purchaseFactor: '', leadTimeDays: '' },
          ])
        }
      >
        <Plus aria-hidden="true" />
        {t('inventory.variantSuppliers.add')}
      </Button>
      <DialogFooter>
        <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>
          {t('common.cancel')}
        </Button>
        <Button type="button" onClick={() => save.mutate()} loading={save.isPending}>
          {t('common.save')}
        </Button>
      </DialogFooter>
    </>
  )
}
