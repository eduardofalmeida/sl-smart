import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { PAGE_SIZE_OPTIONS } from './constants'

interface DataTablePaginationProps {
  /** Página atual, baseada em zero (mesmo padrão do Spring Data). */
  page: number
  pageSize: number
  totalElements: number
  onPageChange: (page: number) => void
  onPageSizeChange?: (size: number) => void
}

export function DataTablePagination({
  page,
  pageSize,
  totalElements,
  onPageChange,
  onPageSizeChange,
}: DataTablePaginationProps) {
  const { t } = useTranslation()
  const totalPages = Math.max(1, Math.ceil(totalElements / pageSize))
  const canPrevious = page > 0
  const canNext = page + 1 < totalPages

  return (
    <div className="flex flex-col-reverse items-center justify-between gap-3 px-1 py-3 text-sm sm:flex-row">
      <span className="text-muted-foreground">{t('common.total', { count: totalElements })}</span>
      <div className="flex items-center gap-3">
        {onPageSizeChange && (
          <div className="hidden items-center gap-2 sm:flex">
            <span className="text-muted-foreground">{t('common.rowsPerPage')}</span>
            <Select value={String(pageSize)} onValueChange={(value) => onPageSizeChange(Number(value))}>
              <SelectTrigger className="h-8 w-20" aria-label={t('common.rowsPerPage')}>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {PAGE_SIZE_OPTIONS.map((size) => (
                  <SelectItem key={size} value={String(size)}>
                    {size}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        )}
        <span aria-live="polite" className="tabular-nums">
          {t('common.page', { page: page + 1, total: totalPages })}
        </span>
        <div className="flex gap-1">
          <Button
            variant="outline"
            size="icon-sm"
            onClick={() => onPageChange(page - 1)}
            disabled={!canPrevious}
            aria-label={t('common.previous')}
          >
            <ChevronLeft />
          </Button>
          <Button
            variant="outline"
            size="icon-sm"
            onClick={() => onPageChange(page + 1)}
            disabled={!canNext}
            aria-label={t('common.next')}
          >
            <ChevronRight />
          </Button>
        </div>
      </div>
    </div>
  )
}
