import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Save, Trash2 } from 'lucide-react'
import { useFieldArray, useForm, useFormContext, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Form } from '@/components/ui/form'
import { CheckboxField, SelectField, TextareaField, TextField } from '@/components/ui/form-fields'
import { Label } from '@/components/ui/label'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { auditApi } from '@/features/audit/api/audit-api'
import { KitchenStationField } from '@/features/dining/components/kitchen-station-field'
import { stationFormValue, stationPayload } from '@/features/dining/components/kitchen-station-value'
import { inventoryApi } from '@/features/inventory/api/inventory-api'
import { refreshSellableCatalog } from '@/features/pos/api/pos-api'
import { emptyToUndefined, formatDateTime, formatMoney, maskDecimal, MONEY_PATTERN, moneyInput, parseDecimal, QUANTITY_PATTERN } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import {
  catalogApi,
  catalogKeys,
  MEASURE_UNITS,
  type Category,
  type MeasureUnit,
  type Product,
  type ProductImage,
  type ProductPayload,
  type ProductType,
} from '../api/catalog-api'
import { splitTokens } from '../tokens'
import { compatibleUnits, NO_PACKAGING, PURCHASE_UNITS } from '../units'
import { InlineCategoryCreate } from './inline-category-create'
import { PendingProductImages, ProductImages } from './product-images'
import { VariantPicker } from './variant-picker'

interface RecipeRow {
  ingredientVariantId: string
  ingredientName: string
  quantity: string
  /** Unidade do insumo (a do estoque) e a unidade em que a quantidade foi digitada. */
  unit: string
  inputUnit: string
}

interface VariantRow {
  id?: string
  name: string
  code: string
  salePrice: string
  costPrice: string
  onHand: string
  active: boolean
  barcodes: string
  recipe: RecipeRow[]
  purchaseUnit: string
  purchaseFactor: string
}

interface ComboRow {
  variantId: string
  name: string
  quantity: string
}

interface ProductForm {
  categoryId: string
  name: string
  description: string
  type: ProductType
  unit: string
  sellable: boolean
  trackStock: boolean
  minStock: string
  ageRestricted: boolean
  sendToKitchen: boolean
  kitchenStationCode: string
  serviceFeeExempt: boolean
  ncm: string
  cest: string
  cfop: string
  tags: string
  variants: VariantRow[]
  comboItems: ComboRow[]
  addonGroupIds: string[]
}

const FIELDS = [
  'categoryId',
  'name',
  'description',
  'type',
  'unit',
  'sellable',
  'trackStock',
  'minStock',
  'ageRestricted',
  'sendToKitchen',
  'kitchenStationCode',
  'serviceFeeExempt',
  'ncm',
  'cest',
  'cfop',
  'tags',
  'variants',
  'comboItems',
  'addonGroupIds',
] as const

function emptyVariant(): VariantRow {
  return {
    name: '',
    code: '',
    salePrice: '',
    costPrice: '',
    onHand: '',
    active: true,
    barcodes: '',
    recipe: [],
    purchaseUnit: NO_PACKAGING,
    purchaseFactor: '',
  }
}

function toForm(product: Product | undefined, ingredient = false): ProductForm {
  if (!product && ingredient) {
    // Insumo (D-126): não aparece no cardápio e controla estoque desde o cadastro.
    return { ...toForm(undefined), sellable: false, trackStock: true }
  }
  return {
    categoryId: product?.categoryId ?? '',
    name: product?.name ?? '',
    description: product?.description ?? '',
    type: product?.type ?? 'STANDARD',
    unit: product?.unit ?? 'UN',
    sellable: product?.sellable ?? true,
    trackStock: product?.trackStock ?? false,
    minStock: moneyInput(product?.minStock),
    ageRestricted: product?.ageRestricted ?? false,
    sendToKitchen: product?.sendToKitchen ?? false,
    kitchenStationCode: stationFormValue(product?.kitchenStationCode),
    serviceFeeExempt: product?.serviceFeeExempt ?? false,
    ncm: product?.ncm ?? '',
    cest: product?.cest ?? '',
    cfop: product?.cfop ?? '',
    tags: product?.tags.join(', ') ?? '',
    variants: product?.variants.map((variant) => ({
      id: variant.id,
      name: variant.name ?? '',
      code: variant.code ?? '',
      salePrice: moneyInput(variant.salePrice),
      costPrice: moneyInput(variant.costPrice),
      onHand: '',
      active: variant.active,
      barcodes: variant.barcodes.join(', '),
      recipe: variant.recipe.map((item) => ({
        ingredientVariantId: item.ingredientVariantId,
        ingredientName: item.ingredientName ?? item.ingredientVariantId,
        quantity: moneyInput(item.inputQuantity ?? item.quantity),
        unit: item.unit ?? '',
        inputUnit: item.inputUnit ?? item.unit ?? '',
      })),
      purchaseUnit: variant.purchaseUnit ?? NO_PACKAGING,
      purchaseFactor: moneyInput(variant.purchaseFactor),
    })) ?? [emptyVariant()],
    comboItems:
      product?.comboItems.map((item) => ({
        variantId: item.variantId,
        name: item.name ?? item.variantId,
        quantity: moneyInput(item.quantity),
      })) ?? [],
    addonGroupIds: product?.addonGroups.map((group) => group.id) ?? [],
  }
}

function toPayload(values: ProductForm, product?: Product): ProductPayload {
  const combo = values.type === 'COMBO'
  return {
    categoryId: values.categoryId,
    name: values.name.trim(),
    description: emptyToUndefined(values.description),
    type: product ? undefined : values.type,
    unit: values.unit as MeasureUnit,
    sellable: combo ? true : values.sellable,
    trackStock: combo ? false : values.trackStock || hasOnHand(values),
    minStock: values.trackStock && !combo ? parseDecimal(values.minStock) : undefined,
    ageRestricted: values.ageRestricted,
    sendToKitchen: values.sendToKitchen,
    kitchenStationCode: values.sendToKitchen ? stationPayload(values.kitchenStationCode) : undefined,
    serviceFeeExempt: values.serviceFeeExempt,
    ncm: emptyToUndefined(values.ncm),
    cest: emptyToUndefined(values.cest),
    cfop: emptyToUndefined(values.cfop),
    tags: splitTokens(values.tags),
    variants: values.variants.map((variant) => ({
      id: variant.id,
      name: emptyToUndefined(variant.name),
      code: emptyToUndefined(variant.code),
      salePrice: parseDecimal(variant.salePrice) ?? '0',
      costPrice: parseDecimal(variant.costPrice),
      active: variant.active,
      barcodes: splitTokens(variant.barcodes),
      recipe: combo
        ? undefined
        : variant.recipe
            .filter((item) => item.ingredientVariantId)
            .map((item) => ({
              ingredientVariantId: item.ingredientVariantId,
              quantity: parseDecimal(item.quantity) ?? '1',
              unit: item.inputUnit && item.inputUnit !== item.unit ? (item.inputUnit as MeasureUnit) : undefined,
            })),
      ...packagingPayload(variant, values.trackStock && !combo),
    })),
    comboItems: combo
      ? values.comboItems.map((item) => ({ variantId: item.variantId, quantity: parseDecimal(item.quantity) ?? '1' }))
      : undefined,
    addonGroupIds: values.sellable && !combo ? values.addonGroupIds : [],
    version: product?.version,
  }
}

function packagingPayload(variant: VariantRow, tracked: boolean): { purchaseUnit?: MeasureUnit; purchaseFactor?: string } {
  const factor = parseDecimal(variant.purchaseFactor)
  if (!tracked || variant.purchaseUnit === NO_PACKAGING || !factor) return {}
  return { purchaseUnit: variant.purchaseUnit as MeasureUnit, purchaseFactor: factor }
}

function hasOnHand(values: ProductForm): boolean {
  return values.type !== 'COMBO' && values.variants.some((variant) => quantityUnits(variant.onHand) > 0n)
}

function quantityUnits(value: string | number | null | undefined): bigint {
  const normalized = parseDecimal(value == null ? undefined : String(value)) ?? '0'
  const negative = normalized.startsWith('-')
  const unsigned = negative ? normalized.slice(1) : normalized
  const [whole, fraction = ''] = unsigned.split('.')
  const milli = (fraction + '000').slice(0, 3)
  const units = BigInt(whole || '0') * 1000n + BigInt(milli)
  return negative ? -units : units
}

/** Custo do produto tem 4 casas; a movimentação aceita dinheiro com 2. */
function moneyForMovement(value: string | undefined): string | undefined {
  const parsed = parseDecimal(value)
  if (!parsed) return undefined
  const negative = parsed.startsWith('-')
  const unsigned = negative ? parsed.slice(1) : parsed
  const [whole, fraction = ''] = unsigned.split('.')
  const padded = (fraction + '000').slice(0, 3)
  let cents = BigInt(whole || '0') * 100n + BigInt(padded.slice(0, 2))
  if ((padded[2] ?? '0') >= '5') cents += 1n
  const text = `${cents / 100n}.${(cents % 100n).toString().padStart(2, '0')}`
  return negative ? `-${text}` : text
}

function unitsToQuantity(units: bigint): string {
  const negative = units < 0n
  const absolute = negative ? -units : units
  const whole = absolute / 1000n
  const fraction = (absolute % 1000n).toString().padStart(3, '0').replace(/0+$/, '')
  const text = fraction ? `${whole}.${fraction}` : `${whole}`
  return negative ? `-${text}` : text
}

async function syncOnHand(saved: Product, values: ProductForm) {
  if (values.type === 'COMBO' || values.variants.every((variant) => variant.onHand.trim() === '')) return
  const page = await inventoryApi.listBalances(saved.name, { page: 0, size: 100 })
  const current = new Map(
    (page.content ?? [])
      .filter((row) => row.productId === saved.id)
      .map((row) => [row.variantId, quantityUnits(row.quantity)]),
  )
  for (let index = 0; index < values.variants.length; index += 1) {
    const typed = values.variants[index]?.onHand.trim() ?? ''
    const variantId = saved.variants[index]?.id
    if (!typed || !variantId) continue
    const delta = quantityUnits(typed) - (current.get(variantId) ?? 0n)
    if (delta === 0n) continue
    await inventoryApi.createMovement({
      variantId,
      reason: delta > 0n ? 'ADJUSTMENT_IN' : 'ADJUSTMENT_OUT',
      quantity: unitsToQuantity(delta > 0n ? delta : -delta),
      unitCost: delta > 0n ? moneyForMovement(values.variants[index]?.costPrice) : undefined,
      notes: 'Quantidade informada no cadastro do produto',
    })
  }
}

function ProductFormContent({
  product,
  ingredient = false,
  categories,
  onDone,
  onCreated,
}: {
  product?: Product
  ingredient?: boolean
  categories: Category[]
  onDone: () => void
  onCreated: (product: Product) => void
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [images, setImages] = React.useState<ProductImage[]>(product?.images ?? [])
  const [creatingCategory, setCreatingCategory] = React.useState(false)
  const [extraCategories, setExtraCategories] = React.useState<Category[]>([])
  const [pendingFiles, setPendingFiles] = React.useState<File[]>([])
  const addons = useQuery({ queryKey: catalogKeys.addons, queryFn: catalogApi.listAddonGroups, staleTime: 60_000 })
  const balances = useQuery({
    queryKey: ['stock', 'balances', 'product', product?.id],
    queryFn: () => inventoryApi.listBalances(product?.name, { page: 0, size: 100 }),
    enabled: Boolean(product?.id),
  })

  const schema = z
    .object({
      categoryId: z.string().min(1, t('validation.required')),
      name: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
      description: z.string().max(1000, t('validation.maxLength', { count: 1000 })),
      type: z.enum(['STANDARD', 'COMBO']),
      unit: z.string().min(1, t('validation.required')),
      sellable: z.boolean(),
      trackStock: z.boolean(),
      minStock: z.string(),
      ageRestricted: z.boolean(),
      sendToKitchen: z.boolean(),
      kitchenStationCode: z.string(),
      serviceFeeExempt: z.boolean(),
      ncm: z.string(),
      cest: z.string(),
      cfop: z.string(),
      tags: z.string(),
      variants: z
        .array(
          z.object({
            id: z.string().optional(),
            name: z.string(),
            code: z.string(),
            salePrice: z.string().regex(MONEY_PATTERN, t('catalog.validation.money')),
            costPrice: z.string().refine((value) => value === '' || QUANTITY_PATTERN.test(value), t('catalog.validation.quantity')),
            onHand: z.string().refine((value) => value.trim() === '' || QUANTITY_PATTERN.test(value), t('catalog.validation.quantity')),
            active: z.boolean(),
            barcodes: z.string(),
            recipe: z.array(
              z.object({
                ingredientVariantId: z.string(),
                ingredientName: z.string(),
                quantity: z.string().regex(QUANTITY_PATTERN, t('catalog.validation.quantity')),
                unit: z.string(),
                inputUnit: z.string(),
              }),
            ),
            purchaseUnit: z.string(),
            purchaseFactor: z
              .string()
              .refine((value) => value.trim() === '' || QUANTITY_PATTERN.test(value), t('catalog.validation.quantity')),
          }),
        )
        .min(1),
      comboItems: z.array(
        z.object({
          variantId: z.string(),
          name: z.string(),
          quantity: z.string().regex(QUANTITY_PATTERN, t('catalog.validation.quantity')),
        }),
      ),
      addonGroupIds: z.array(z.string()),
    })
    .superRefine((values, ctx) => {
      if (values.variants.length > 1) {
        values.variants.forEach((variant, index) => {
          if (!variant.name.trim()) {
            ctx.addIssue({ code: 'custom', path: ['variants', index, 'name'], message: t('validation.required') })
          }
        })
      }
      if (values.type === 'COMBO' && values.comboItems.length === 0) {
        ctx.addIssue({ code: 'custom', path: ['comboItems'], message: t('catalog.products.comboRequired') })
      }
      if (values.trackStock && values.type !== 'COMBO' && values.minStock && !QUANTITY_PATTERN.test(values.minStock)) {
        ctx.addIssue({ code: 'custom', path: ['minStock'], message: t('catalog.validation.quantity') })
      }
    })

  const form = useForm<ProductForm>({ resolver: zodResolver(schema), defaultValues: toForm(product, ingredient) })

  React.useEffect(() => {
    if (!product || !balances.data) return
    product.variants.forEach((variant, index) => {
      if (form.getFieldState(`variants.${index}.onHand`).isDirty) return
      const row = balances.data.content?.find((item) => item.variantId === variant.id)
      form.setValue(`variants.${index}.onHand`, row ? maskDecimal(String(row.quantity), 4) : '', { shouldDirty: false })
    })
  }, [balances.data, form, product])
  const variants = useFieldArray({ control: form.control, name: 'variants' })
  const comboItems = useFieldArray({ control: form.control, name: 'comboItems' })
  const type = useWatch({ control: form.control, name: 'type' })
  const sellable = useWatch({ control: form.control, name: 'sellable' })
  const trackStock = useWatch({ control: form.control, name: 'trackStock' })
  const sendsToKitchen = useWatch({ control: form.control, name: 'sendToKitchen' })
  const combo = type === 'COMBO'

  const save = useMutation({
    mutationFn: (values: ProductForm) => {
      const payload = toPayload(values, product)
      return product ? catalogApi.updateProduct(product.id, payload) : catalogApi.createProduct(payload)
    },
    onSuccess: async (saved, values) => {
      let stockFailed = false
      try {
        await syncOnHand(saved, values)
      } catch (error) {
        stockFailed = true
        toastApiError(error)
      }
      await queryClient.invalidateQueries({ queryKey: catalogKeys.products })
      await queryClient.invalidateQueries({ queryKey: ['stock'] })
      await refreshSellableCatalog(queryClient)
      if (product) {
        if (!stockFailed) {
          toast.success(t('catalog.products.updated'))
          onDone()
        }
        return
      }
      let images = saved.images
      let photosFailed = false
      for (const file of pendingFiles) {
        try {
          images = await catalogApi.addProductImage(saved.id, file)
        } catch (error) {
          photosFailed = true
          toastApiError(error)
          break
        }
      }
      toast.success(photosFailed ? t('catalog.products.createdPhotos') : t('catalog.products.created'))
      onCreated({ ...saved, images })
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  const knownIds = new Set(categories.map((category) => category.id))
  const availableCategories = [...categories, ...extraCategories.filter((category) => !knownIds.has(category.id))]
  const categoryOptions = availableCategories
    .filter((category) => category.active || category.id === product?.categoryId)
    .map((category) => ({
      value: category.id,
      label: category.parentId
        ? `${availableCategories.find((parent) => parent.id === category.parentId)?.name ?? ''} / ${category.name}`
        : category.name,
    }))

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-6">
          <section className="grid gap-4">
            <h3 className="text-sm font-medium">{t('catalog.products.sections.identity')}</h3>
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField name="name" label={t('common.name')} className="sm:col-span-2" />
            <SelectField
              name="categoryId"
              label={t('catalog.category')}
              options={categoryOptions}
              placeholder={t('common.select')}
              labelAction={
                <Button type="button" variant="link" size="sm" className="h-auto px-0" onClick={() => setCreatingCategory((open) => !open)}>
                  {t('catalog.categories.new')}
                </Button>
              }
            />
            <SelectField
              name="type"
              label={t('catalog.products.type')}
              options={[{ value: 'STANDARD', label: t('catalog.types.STANDARD') }, { value: 'COMBO', label: t('catalog.types.COMBO') }]}
              disabled={Boolean(product)}
              description={product ? t('catalog.products.typeLocked') : undefined}
            />
            <SelectField
              name="unit"
              label={t('catalog.unit')}
              options={MEASURE_UNITS.map((unit) => ({ value: unit, label: t(`catalog.units.${unit}`) }))}
            />
            <TextField name="tags" label={t('catalog.tags')} description={t('catalog.tagsHint')} />
            {creatingCategory ? (
              <InlineCategoryCreate
                categories={availableCategories}
                onCancel={() => setCreatingCategory(false)}
                onCreated={(category) => {
                  setExtraCategories((current) => [...current, category])
                  form.setValue('categoryId', category.id, { shouldValidate: true, shouldDirty: true })
                  setCreatingCategory(false)
                }}
              />
            ) : null}
          </div>
          <TextareaField name="description" label={t('common.description')} />
          </section>
          <section className="grid gap-3">
            <h3 className="text-sm font-medium">{t('catalog.products.sections.sale')}</h3>
          <div className="grid gap-3 sm:grid-cols-2">
            {!combo && <CheckboxField name="sellable" label={t('catalog.products.sellable')} />}
            {!combo && <CheckboxField name="trackStock" label={t('catalog.products.trackStock')} />}
            <CheckboxField name="ageRestricted" label={t('catalog.products.ageRestricted')} />
            <CheckboxField name="sendToKitchen" label={t('catalog.products.sendToKitchen')} />
            <CheckboxField
              name="serviceFeeExempt"
              label={t('dining.serviceFee.exempt')}
              description={t('dining.serviceFee.productExemptHint')}
            />
          </div>
          {sendsToKitchen ? (
            <KitchenStationField
              name="kitchenStationCode"
              label={t('kitchen.stationField')}
              inheritLabel={t('kitchen.productInherit')}
              current={product?.kitchenStationCode}
            />
          ) : null}
          </section>
          {!combo && (
            <section className="grid gap-3">
              <h3 className="text-sm font-medium">{t('catalog.products.sections.stock')}</h3>
              <p className="text-xs text-muted-foreground">{t('catalog.products.stockSectionHint')}</p>
              {trackStock ? <TextField name="minStock" label={t('catalog.products.minStock')} mask="quantity" /> : null}
            </section>
          )}
          <section className="grid gap-3">
            <h3 className="text-sm font-medium">{t('catalog.products.sections.fiscal')}</h3>
          <div className="grid gap-4 sm:grid-cols-3">
            <TextField name="ncm" label={t('catalog.products.ncm')} mask="ncm" />
            <TextField name="cest" label={t('catalog.products.cest')} mask="cest" />
            <TextField name="cfop" label={t('catalog.products.cfop')} mask="cfop" />
          </div>
          </section>

          <section className="grid gap-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-medium">{t('catalog.products.sections.pricing')}</h3>
              {!combo && (
                <Button type="button" variant="outline" size="sm" onClick={() => variants.append(emptyVariant())}>
                  <Plus aria-hidden="true" />
                  {t('catalog.products.addVariant')}
                </Button>
              )}
            </div>
            <p className="text-xs text-muted-foreground">
              {combo ? t('catalog.products.comboVariantHint') : t('catalog.products.variantsHint')}
            </p>
            {variants.fields.map((field, index) => (
              <VariantFields
                key={field.id}
                index={index}
                product={product}
                combo={combo}
                canRemove={!combo && variants.fields.length > 1}
                onRemove={() => variants.remove(index)}
              />
            ))}
          </section>

          {combo && (
            <section className="grid gap-3">
              <h3 className="text-sm font-medium">{t('catalog.products.comboItems')}</h3>
              <VariantPicker
                label={t('catalog.products.addComboItem')}
                excludeProductId={product?.id}
                excludeVariantIds={comboItems.fields.map((item) => item.variantId)}
                onSelect={(option) =>
                  comboItems.append({ variantId: option.variantId, name: option.displayName, quantity: '1' })
                }
              />
              {comboItems.fields.map((field, index) => (
                <div key={field.id} className="flex items-end gap-3">
                  <p className="flex-1 text-sm">{form.getValues(`comboItems.${index}.name`)}</p>
                  <TextField name={`comboItems.${index}.quantity`} label={t('catalog.quantity')} mask="quantity" className="w-28" />
                  <Button type="button" variant="ghost" size="icon-sm" onClick={() => comboItems.remove(index)} aria-label={t('common.remove')}>
                    <Trash2 aria-hidden="true" />
                  </Button>
                </div>
              ))}
            </section>
          )}

          {sellable && !combo && (
            <section className="grid gap-2">
              <h3 className="text-sm font-medium">{t('catalog.addons.title')}</h3>
              {(addons.data ?? [])
                .filter((group) => group.active || form.getValues('addonGroupIds').includes(group.id))
                .map((group) => (
                  <div key={group.id} className="flex items-center gap-2">
                    <Checkbox
                      id={`addon-${group.id}`}
                      checked={form.watch('addonGroupIds').includes(group.id)}
                      onCheckedChange={(checked) => {
                        const current = form.getValues('addonGroupIds')
                        form.setValue(
                          'addonGroupIds',
                          checked === true ? [...current, group.id] : current.filter((id) => id !== group.id),
                          { shouldDirty: true },
                        )
                      }}
                    />
                    <Label htmlFor={`addon-${group.id}`}>{group.name}</Label>
                  </div>
                ))}
            </section>
          )}

          {product ? <ProductHistory productId={product.id} /> : null}
          {product ? (
            <ProductImages productId={product.id} version={product.version} images={images} onChange={setImages} />
          ) : (
            <PendingProductImages files={pendingFiles} onChange={setPendingFiles} />
          )}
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

function VariantFields({
  index,
  product,
  combo,
  canRemove,
  onRemove,
}: {
  index: number
  product?: Product
  combo: boolean
  canRemove: boolean
  onRemove: () => void
}) {
  const { t } = useTranslation()
  const form = useFormContext<ProductForm>()
  const recipe = useFieldArray({ control: form.control, name: `variants.${index}.recipe` })
  const tracked = useWatch({ control: form.control, name: 'trackStock' })
  const purchaseUnit = useWatch({ control: form.control, name: `variants.${index}.purchaseUnit` })
  const variantId = form.watch(`variants.${index}.id`)
  const saved = product?.variants.find((variant) => variant.id === variantId)

  return (
    <div className="grid gap-3 rounded-lg border p-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <TextField name={`variants.${index}.name`} label={t('catalog.products.variantName')} />
        <TextField name={`variants.${index}.code`} label={t('catalog.products.code')} />
        <TextField name={`variants.${index}.salePrice`} label={t('catalog.price')} mask="money" />
        <TextField name={`variants.${index}.costPrice`} label={t('catalog.cost')} mask="quantity" currency />
        {saved?.marginPercent != null && saved.marginPercent !== '' ? (
          <p className="text-sm text-muted-foreground sm:col-span-2">
            {t('catalog.products.margin')}: {String(saved.marginPercent).replace('.', ',')}%
            {saved.recipeCost != null && saved.recipeCost !== ''
              ? ` · ${t('catalog.products.recipeCost')}: ${formatMoney(saved.recipeCost)}`
              : ''}
          </p>
        ) : null}
        {!combo && (
          <TextField
            name={`variants.${index}.onHand`}
            label={t('catalog.products.onHand')}
            description={t('catalog.products.onHandHint')}
            mask="quantity"
            className="sm:col-span-2"
          />
        )}
        <TextField
          name={`variants.${index}.barcodes`}
          label={t('catalog.products.barcodes')}
          description={t('catalog.products.barcodesHint')}
          className="sm:col-span-2"
        />
      </div>
      <div className="flex items-center justify-between">
        <CheckboxField name={`variants.${index}.active`} label={t('common.active')} />
        {canRemove && (
          <Button type="button" variant="ghost" size="sm" onClick={onRemove}>
            <Trash2 aria-hidden="true" />
            {t('common.remove')}
          </Button>
        )}
      </div>
      {!combo && tracked && (
        <div className="grid gap-3 sm:grid-cols-2">
          <SelectField
            name={`variants.${index}.purchaseUnit`}
            label={t('catalog.products.purchaseUnit')}
            description={t('catalog.products.purchaseUnitHint')}
            options={[
              { value: NO_PACKAGING, label: t('catalog.products.noPackaging') },
              ...PURCHASE_UNITS.map((unit) => ({ value: unit, label: t(`catalog.units.${unit}`) })),
            ]}
          />
          {purchaseUnit !== NO_PACKAGING && (
            <TextField
              name={`variants.${index}.purchaseFactor`}
              label={t('catalog.products.purchaseFactor', { unit: t(`catalog.units.${purchaseUnit}`).toLowerCase() })}
              mask="quantity"
            />
          )}
        </div>
      )}
      {!combo && (
        <div className="grid gap-2">
          <h4 className="text-xs font-medium text-muted-foreground">{t('catalog.products.recipe')}</h4>
          <VariantPicker
            label={t('catalog.products.addIngredient')}
            excludeProductId={product?.id}
            excludeVariantIds={recipe.fields.map((item) => item.ingredientVariantId)}
            onSelect={(option) =>
              recipe.append({
                ingredientVariantId: option.variantId,
                ingredientName: option.displayName,
                quantity: '1',
                unit: option.unit,
                inputUnit: option.unit,
              })
            }
          />
          {recipe.fields.map((field, recipeIndex) => (
            <div key={field.id} className="flex items-end gap-3">
              <p className="flex-1 text-sm">{form.getValues(`variants.${index}.recipe.${recipeIndex}.ingredientName`)}</p>
              <TextField name={`variants.${index}.recipe.${recipeIndex}.quantity`} label={t('catalog.quantity')} mask="quantity" className="w-28" />
              <RecipeUnitField name={`variants.${index}.recipe.${recipeIndex}.inputUnit`} unit={field.unit} />
              <Button type="button" variant="ghost" size="icon-sm" onClick={() => recipe.remove(recipeIndex)} aria-label={t('common.remove')}>
                <Trash2 aria-hidden="true" />
              </Button>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

/** Unidade da quantidade da ficha técnica: 50 ml de uma garrafa em litros, 150 g de carne em kg (D-126). */
function RecipeUnitField({ name, unit }: { name: `variants.${number}.recipe.${number}.inputUnit`; unit: string }) {
  const { t } = useTranslation()
  const units = compatibleUnits(unit as MeasureUnit)
  if (units.length < 2) {
    return unit ? <p className="pb-2 text-sm text-muted-foreground">{unit.toLowerCase()}</p> : null
  }
  return (
    <SelectField
      name={name}
      label={t('catalog.unit')}
      className="w-28"
      options={units.map((value) => ({ value, label: value.toLowerCase() }))}
    />
  )
}

function ProductHistory({ productId }: { productId: string }) {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const query = useQuery({
    queryKey: ['audit', 'product', productId],
    queryFn: () => auditApi.list({ entityType: 'PRODUCT', entityId: productId }, { page: 0, size: 8 }),
    enabled: can(PERMISSIONS.auditView),
    retry: false,
  })
  if (!can(PERMISSIONS.auditView) || query.isError) return null
  const entries = query.data?.content ?? []
  return (
    <section className="grid gap-2">
      <h3 className="text-sm font-medium">{t('catalog.products.sections.history')}</h3>
      {query.isPending ? (
        <p className="text-sm text-muted-foreground">{t('common.loading')}</p>
      ) : entries.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('catalog.products.historyEmpty')}</p>
      ) : (
        <ul className="grid gap-1 text-sm">
          {entries.map((entry) => (
            <li key={entry.id} className="flex flex-wrap justify-between gap-2">
              <span>{t(`audit.actions.${entry.action}`, { defaultValue: entry.action })}</span>
              <span className="text-muted-foreground">{formatDateTime(entry.createdAt)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

export function ProductFormSheet({
  open,
  loading = false,
  onOpenChange,
  product,
  ingredient = false,
  categories,
  onCreated,
}: {
  open: boolean
  loading?: boolean
  onOpenChange: (open: boolean) => void
  product?: Product
  /** Cadastro de insumo: já vem como não vendável e com controle de estoque. */
  ingredient?: boolean
  categories: Category[]
  onCreated: (product: Product) => void
}) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="3xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>
            {product || loading
              ? t('catalog.products.editTitle')
              : ingredient
                ? t('catalog.products.createIngredientTitle')
                : t('catalog.products.createTitle')}
          </SheetTitle>
          <SheetDescription>{t('catalog.products.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && loading ? (
          <SheetBody>
            <p className="text-sm text-muted-foreground">{t('catalog.products.loading')}</p>
          </SheetBody>
        ) : null}
        {open && !loading ? (
          <ProductFormContent
            key={product?.id ?? (ingredient ? 'new-ingredient' : 'new')}
            product={product}
            ingredient={ingredient}
            categories={categories}
            onDone={() => onOpenChange(false)}
            onCreated={onCreated}
          />
        ) : null}
      </SheetContent>
    </Sheet>
  )
}
