import * as React from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { SectionHeading } from '@/components/layout/section-heading'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { maskDecimal, parseDecimal } from '@/lib/format'
import { financeApi, type CategoryKind, type CostCenter, type FinancialCategory } from '../api/finance-api'

export function FinanceCatalog({
  canManage,
  categories,
  centers,
  commissionPercent,
}: {
  canManage: boolean
  categories: FinancialCategory[]
  centers: CostCenter[]
  commissionPercent?: string
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['finance'] })
  const [code, setCode] = React.useState('')
  const [name, setName] = React.useState('')
  const [kind, setKind] = React.useState<CategoryKind>('EXPENSE')
  const [centerCode, setCenterCode] = React.useState('')
  const [centerName, setCenterName] = React.useState('')
  const [percentDraft, setPercentDraft] = React.useState<string | null>(null)
  const percent = percentDraft ?? commissionPercent ?? ''

  const createCategory = useMutation({
    mutationFn: () => financeApi.createCategory({ code: code.trim().toUpperCase(), name: name.trim(), kind }),
    onSuccess: async () => {
      toast.success(t('finance.categoryCreated'))
      setCode('')
      setName('')
      await refresh()
    },
    onError: (error) => toastApiError(error),
  })
  const toggleCategory = useMutation({
    mutationFn: (category: FinancialCategory) =>
      category.active ? financeApi.deactivateCategory(category.id) : financeApi.activateCategory(category.id),
    onSuccess: refresh,
    onError: (error) => toastApiError(error),
  })
  const createCenter = useMutation({
    mutationFn: () => financeApi.createCostCenter({ code: centerCode.trim().toUpperCase(), name: centerName.trim() }),
    onSuccess: async () => {
      toast.success(t('finance.centerCreated'))
      setCenterCode('')
      setCenterName('')
      await refresh()
    },
    onError: (error) => toastApiError(error),
  })
  const toggleCenter = useMutation({
    mutationFn: (center: CostCenter) =>
      center.active ? financeApi.deactivateCostCenter(center.id) : financeApi.activateCostCenter(center.id),
    onSuccess: refresh,
    onError: (error) => toastApiError(error),
  })
  const savePercent = useMutation({
    mutationFn: () => financeApi.updateSettings(parseDecimal(percent) ?? '0'),
    onSuccess: async () => {
      toast.success(t('finance.commissionSaved'))
      setPercentDraft(null)
      await refresh()
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <div className="grid gap-8 lg:grid-cols-2">
      <section className="grid gap-3">
        <SectionHeading title={t('finance.categories')} />
        {canManage ? (
          <form
            className="grid gap-2 sm:grid-cols-2"
            onSubmit={(event) => {
              event.preventDefault()
              createCategory.mutate()
            }}
          >
            <div className="grid gap-2">
              <Label htmlFor="category-code">{t('finance.code')}</Label>
              <Input id="category-code" value={code} onChange={(event) => setCode(event.target.value.toUpperCase())} required />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="category-name">{t('finance.name')}</Label>
              <Input id="category-name" value={name} onChange={(event) => setName(event.target.value)} required />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="category-kind">{t('finance.kind')}</Label>
              <NativeSelect id="category-kind" value={kind} onChange={(event) => setKind(event.target.value as CategoryKind)}>
                <option value="INCOME">{t('finance.categoryKinds.INCOME')}</option>
                <option value="COGS">{t('finance.categoryKinds.COGS')}</option>
                <option value="EXPENSE">{t('finance.categoryKinds.EXPENSE')}</option>
              </NativeSelect>
            </div>
            <div className="flex items-end">
              <Button type="submit" loading={createCategory.isPending}>{t('common.save')}</Button>
            </div>
          </form>
        ) : null}
        <ul className="grid gap-1">
          {categories.map((item) => (
            <li key={item.id} className="flex items-center justify-between gap-2 rounded-lg border px-3 py-2 text-sm">
              <span>
                {item.name}
                <span className="text-muted-foreground"> · {t(`finance.categoryKinds.${item.kind}`)}</span>
              </span>
              <span className="flex items-center gap-2">
                <Badge variant={item.active ? 'success' : 'secondary'}>{item.active ? t('common.active') : t('common.inactive')}</Badge>
                {canManage ? (
                  <Button size="sm" variant="outline" onClick={() => toggleCategory.mutate(item)}>
                    {item.active ? t('common.deactivate') : t('common.activate')}
                  </Button>
                ) : null}
              </span>
            </li>
          ))}
        </ul>
      </section>
      <section className="grid content-start gap-3">
        <SectionHeading title={t('finance.costCenters')} />
        {canManage ? (
          <form
            className="grid gap-2 sm:grid-cols-2"
            onSubmit={(event) => {
              event.preventDefault()
              createCenter.mutate()
            }}
          >
            <div className="grid gap-2">
              <Label htmlFor="center-code">{t('finance.code')}</Label>
              <Input id="center-code" value={centerCode} onChange={(event) => setCenterCode(event.target.value.toUpperCase())} required />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="center-name">{t('finance.name')}</Label>
              <Input id="center-name" value={centerName} onChange={(event) => setCenterName(event.target.value)} required />
            </div>
            <div className="sm:col-span-2">
              <Button type="submit" loading={createCenter.isPending}>{t('common.save')}</Button>
            </div>
          </form>
        ) : null}
        <ul className="grid gap-1">
          {centers.map((item) => (
            <li key={item.id} className="flex items-center justify-between gap-2 rounded-lg border px-3 py-2 text-sm">
              <span>{item.name}</span>
              <span className="flex items-center gap-2">
                <Badge variant={item.active ? 'success' : 'secondary'}>{item.active ? t('common.active') : t('common.inactive')}</Badge>
                {canManage ? (
                  <Button size="sm" variant="outline" onClick={() => toggleCenter.mutate(item)}>
                    {item.active ? t('common.deactivate') : t('common.activate')}
                  </Button>
                ) : null}
              </span>
            </li>
          ))}
        </ul>
        <form
          className="grid max-w-xs gap-2"
          onSubmit={(event) => {
            event.preventDefault()
            if (canManage) savePercent.mutate()
          }}
        >
          <Label htmlFor="commission-percent">{t('finance.commissionPercent')}</Label>
          <Input
            id="commission-percent"
            value={maskDecimal(percent, 2)}
            onChange={(event) => setPercentDraft(maskDecimal(event.target.value, 2))}
            inputMode="decimal"
            disabled={!canManage}
          />
          {canManage ? <Button type="submit" loading={savePercent.isPending}>{t('common.save')}</Button> : null}
        </form>
      </section>
    </div>
  )
}
