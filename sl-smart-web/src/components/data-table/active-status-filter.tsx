import { useTranslation } from 'react-i18next'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'

const ALL = 'ALL'

export function ActiveStatusFilter({
  value,
  onChange,
  allLabel,
}: {
  value: boolean | undefined
  onChange: (value: boolean | undefined) => void
  allLabel?: string
}) {
  const { t } = useTranslation()
  const selected = value === undefined ? ALL : value ? 'ACTIVE' : 'INACTIVE'
  return (
    <Select value={selected} onValueChange={(next) => onChange(next === ALL ? undefined : next === 'ACTIVE')}>
      <SelectTrigger className="w-40" aria-label={t('common.status')}>
        <SelectValue />
      </SelectTrigger>
      <SelectContent>
        <SelectItem value={ALL}>{allLabel ?? t('catalog.allStatuses')}</SelectItem>
        <SelectItem value="ACTIVE">{t('common.active')}</SelectItem>
        <SelectItem value="INACTIVE">{t('common.inactive')}</SelectItem>
      </SelectContent>
    </Select>
  )
}
