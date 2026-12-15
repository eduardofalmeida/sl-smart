import * as React from 'react'
import { useMutation } from '@tanstack/react-query'
import { Download, Upload } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { ApiError } from '@/lib/api/api-error'
import { catalogApi } from '../api/catalog-api'

export function CatalogImportDialog({
  open,
  onOpenChange,
  onImported,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  onImported: () => void
}) {
  const { t } = useTranslation()
  const [file, setFile] = React.useState<File | null>(null)
  const [errors, setErrors] = React.useState<string[]>([])

  const importFile = useMutation({
    mutationFn: (selected: File) => catalogApi.importCatalog(selected),
    onSuccess: (result) => {
      toast.success(
        t('catalog.import.success', { created: result.createdProducts, updated: result.updatedProducts }),
      )
      setFile(null)
      setErrors([])
      onImported()
      onOpenChange(false)
    },
    onError: (error) => {
      const apiError = ApiError.from(error)
      const details = apiError.details
        .map((detail) => (detail.field ? `${detail.field}: ${detail.message}` : detail.message))
        .filter(Boolean)
      setErrors(details.length > 0 ? details : [apiError.message])
    },
  })

  const download = async (kind: 'template' | 'export', format: 'csv' | 'xlsx') => {
    try {
      if (kind === 'template') await catalogApi.downloadTemplate(format)
      else await catalogApi.exportCatalog(format)
    } catch (error) {
      toastApiError(error)
    }
  }

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (!next) {
          setFile(null)
          setErrors([])
        }
        onOpenChange(next)
      }}
    >
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>{t('catalog.import.title')}</DialogTitle>
          <DialogDescription>{t('catalog.import.description')}</DialogDescription>
        </DialogHeader>
        <div className="grid gap-4">
          <div className="flex flex-wrap gap-2">
            <Button type="button" variant="outline" size="sm" onClick={() => void download('template', 'xlsx')}>
              <Download aria-hidden="true" />
              {t('catalog.import.templateXlsx')}
            </Button>
            <Button type="button" variant="outline" size="sm" onClick={() => void download('template', 'csv')}>
              <Download aria-hidden="true" />
              {t('catalog.import.templateCsv')}
            </Button>
            <Button type="button" variant="outline" size="sm" onClick={() => void download('export', 'xlsx')}>
              <Download aria-hidden="true" />
              {t('catalog.import.exportXlsx')}
            </Button>
            <Button type="button" variant="outline" size="sm" onClick={() => void download('export', 'csv')}>
              <Download aria-hidden="true" />
              {t('catalog.import.exportCsv')}
            </Button>
          </div>
          <div className="grid gap-2">
            <Label htmlFor="catalog-import-file">{t('catalog.import.file')}</Label>
            <input
              id="catalog-import-file"
              type="file"
              accept=".csv,.xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
              onChange={(event) => {
                setFile(event.target.files?.[0] ?? null)
                setErrors([])
              }}
            />
          </div>
          {errors.length > 0 && (
            <div role="alert" className="rounded-lg border border-destructive/40 bg-destructive/5 p-3 text-sm">
              <p className="font-medium">{t('catalog.import.nothingSaved')}</p>
              <ul className="mt-2 list-disc space-y-1 pl-5">
                {errors.map((message) => (
                  <li key={message}>{message}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={importFile.isPending}>
            {t('common.cancel')}
          </Button>
          <Button
            type="button"
            loading={importFile.isPending}
            disabled={!file}
            onClick={() => file && importFile.mutate(file)}
          >
            <Upload aria-hidden="true" />
            {t('catalog.import.submit')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
