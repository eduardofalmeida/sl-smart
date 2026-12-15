import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { ApiError } from '@/lib/api/api-error'
import { catalogApi, catalogKeys, type Category } from '../api/catalog-api'

const NONE = '__none__'

export function InlineCategoryCreate({
  categories,
  onCreated,
  onCancel,
}: {
  categories: Category[]
  onCreated: (category: Category) => void
  onCancel: () => void
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [name, setName] = useState('')
  const [parentId, setParentId] = useState(NONE)
  const [error, setError] = useState<string | null>(null)
  const parents = categories.filter((category) => category.active && !category.parentId)

  const create = useMutation({
    mutationFn: () =>
      catalogApi.createCategory({
        name: name.trim(),
        parentId: parentId === NONE ? undefined : parentId,
        sortOrder: 0,
      }),
    onSuccess: async (category) => {
      await queryClient.invalidateQueries({ queryKey: catalogKeys.categories })
      toast.success(t('catalog.categories.created'))
      onCreated(category)
    },
    onError: (failure) => setError(ApiError.from(failure).message),
  })

  const submit = () => {
    const trimmed = name.trim()
    if (!trimmed) {
      setError(t('validation.required'))
      return
    }
    if (trimmed.length > 80) {
      setError(t('validation.maxLength', { count: 80 }))
      return
    }
    setError(null)
    create.mutate()
  }

  return (
    <div className="grid gap-3 rounded-lg border bg-muted/30 p-3 sm:col-span-2">
      <p className="text-sm text-muted-foreground">{t('catalog.products.createCategoryHint')}</p>
      <div className="grid gap-3 sm:grid-cols-2">
        <div className="grid gap-2">
          <Label htmlFor="inline-category-name">{t('catalog.products.categoryName')}</Label>
          <Input
            id="inline-category-name"
            value={name}
            maxLength={80}
            onChange={(event) => {
              setName(event.target.value)
              setError(null)
            }}
          />
        </div>
        <div className="grid gap-2">
          <Label htmlFor="inline-category-parent">{t('catalog.categories.parent')}</Label>
          <Select value={parentId} onValueChange={setParentId}>
            <SelectTrigger id="inline-category-parent">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={NONE}>{t('catalog.categories.noParent')}</SelectItem>
              {parents.map((parent) => (
                <SelectItem key={parent.id} value={parent.id}>
                  {parent.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
      </div>
      {error ? (
        <p className="text-xs font-medium text-destructive" role="alert">
          {error}
        </p>
      ) : null}
      <div className="flex flex-wrap justify-end gap-2">
        <Button type="button" variant="outline" size="sm" onClick={onCancel} disabled={create.isPending}>
          {t('common.cancel')}
        </Button>
        <Button type="button" size="sm" onClick={submit} loading={create.isPending}>
          {t('catalog.products.createCategory')}
        </Button>
      </div>
    </div>
  )
}
