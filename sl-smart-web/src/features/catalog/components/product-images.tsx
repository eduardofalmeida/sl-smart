import { ArrowDown, ArrowUp, Trash2, Upload } from 'lucide-react'
import { useMutation } from '@tanstack/react-query'
import * as React from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { catalogApi, type ProductImage } from '../api/catalog-api'

const MAX_IMAGES = 8
const MAX_BYTES = 5 * 1024 * 1024

export function ProductImages({
  productId,
  version,
  images,
  onChange,
}: {
  productId: string
  version: number
  images: ProductImage[]
  onChange: (images: ProductImage[]) => void
}) {
  const { t } = useTranslation()

  const add = useMutation({
    mutationFn: (file: File) => catalogApi.addProductImage(productId, file),
    onSuccess: onChange,
    onError: (error) => toastApiError(error),
  })
  const remove = useMutation({
    mutationFn: (imageId: string) => catalogApi.removeProductImage(productId, imageId),
    onSuccess: onChange,
    onError: (error) => toastApiError(error),
  })
  const reorder = useMutation({
    mutationFn: (imageIds: string[]) => catalogApi.reorderProductImages(productId, imageIds, version),
    onSuccess: onChange,
    onError: (error) => toastApiError(error),
  })

  const move = (index: number, delta: number) => {
    const next = [...images]
    const target = index + delta
    if (target < 0 || target >= next.length) return
    const [item] = next.splice(index, 1)
    if (!item) return
    next.splice(target, 0, item)
    void reorder.mutate(next.map((image) => image.id))
  }

  const onFile = (file: File | undefined) => {
    if (!file) return
    if (file.size > MAX_BYTES) {
      toast.error(t('catalog.images.tooLarge'))
      return
    }
    add.mutate(file)
  }

  return (
    <div className="grid gap-3">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-sm font-medium">{t('catalog.images.title')}</h3>
        {images.length < MAX_IMAGES && (
          <Label className="inline-flex cursor-pointer items-center gap-2 text-sm font-medium text-primary">
            <Upload className="size-4" aria-hidden="true" />
            {t('catalog.images.upload')}
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp"
              className="sr-only"
              onChange={(event) => {
                onFile(event.target.files?.[0])
                event.target.value = ''
              }}
            />
          </Label>
        )}
      </div>
      <p className="text-xs text-muted-foreground">{t('catalog.images.hint')}</p>
      {images.length === 0 ? <p className="text-sm text-muted-foreground">{t('catalog.images.empty')}</p> : (
        <ul className="grid gap-2">
          {images.map((image, index) => (
            <li key={image.id} className="flex items-center gap-3 rounded-lg border p-2">
              <img src={image.thumbnailUrl} alt="" className="size-14 rounded-md object-cover" />
              <span className="flex-1 text-xs text-muted-foreground">
                {index === 0 ? t('catalog.images.primary') : t('catalog.images.extra', { n: index + 1 })}
              </span>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                disabled={index === 0 || reorder.isPending}
                onClick={() => move(index, -1)}
                aria-label={t('catalog.images.moveUp')}
              >
                <ArrowUp aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                disabled={index === images.length - 1 || reorder.isPending}
                onClick={() => move(index, 1)}
                aria-label={t('catalog.images.moveDown')}
              >
                <ArrowDown aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                disabled={remove.isPending}
                onClick={() => remove.mutate(image.id)}
                aria-label={t('common.delete')}
              >
                <Trash2 aria-hidden="true" />
              </Button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

const ACCEPT = ['image/jpeg', 'image/png', 'image/webp']

export function PendingProductImages({ files, onChange }: { files: File[]; onChange: (files: File[]) => void }) {
  const { t } = useTranslation()
  const previews = React.useMemo(() => files.map((file) => ({ file, url: URL.createObjectURL(file) })), [files])

  React.useEffect(() => {
    return () => {
      for (const preview of previews) URL.revokeObjectURL(preview.url)
    }
  }, [previews])

  const add = (file: File | undefined) => {
    if (!file) return
    if (!ACCEPT.includes(file.type)) {
      toast.error(t('catalog.images.hint'))
      return
    }
    if (file.size > MAX_BYTES) {
      toast.error(t('catalog.images.tooLarge'))
      return
    }
    if (files.length >= MAX_IMAGES) return
    onChange([...files, file])
  }

  const move = (index: number, delta: number) => {
    const next = [...files]
    const target = index + delta
    if (target < 0 || target >= next.length) return
    const [item] = next.splice(index, 1)
    if (!item) return
    next.splice(target, 0, item)
    onChange(next)
  }

  return (
    <div className="grid gap-3">
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-sm font-medium">{t('catalog.images.title')}</h3>
        {files.length < MAX_IMAGES && (
          <Label className="inline-flex cursor-pointer items-center gap-2 text-sm font-medium text-primary">
            <Upload className="size-4" aria-hidden="true" />
            {t('catalog.images.upload')}
            <input
              type="file"
              accept={ACCEPT.join(',')}
              className="sr-only"
              onChange={(event) => {
                add(event.target.files?.[0])
                event.target.value = ''
              }}
            />
          </Label>
        )}
      </div>
      <p className="text-xs text-muted-foreground">{t('catalog.images.hint')}</p>
      <p className="text-xs text-muted-foreground">{t('catalog.images.pending')}</p>
      {files.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('catalog.images.empty')}</p>
      ) : (
        <ul className="grid gap-2">
          {previews.map((preview, index) => (
            <li key={preview.url} className="flex items-center gap-3 rounded-lg border p-2">
              <img src={preview.url} alt="" className="size-14 rounded-md object-cover" />
              <span className="flex-1 truncate text-xs text-muted-foreground">
                {index === 0 ? t('catalog.images.primary') : preview.file.name}
              </span>
              <Button type="button" variant="ghost" size="icon-sm" disabled={index === 0} onClick={() => move(index, -1)} aria-label={t('catalog.images.moveUp')}>
                <ArrowUp aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                disabled={index === files.length - 1}
                onClick={() => move(index, 1)}
                aria-label={t('catalog.images.moveDown')}
              >
                <ArrowDown aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                onClick={() => onChange(files.filter((_, current) => current !== index))}
                aria-label={t('common.delete')}
              >
                <Trash2 aria-hidden="true" />
              </Button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
