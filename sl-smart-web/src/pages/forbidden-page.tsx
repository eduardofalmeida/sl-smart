import { ShieldX } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/feedback/empty-state'
import { Button } from '@/components/ui/button'

export function ForbiddenPage() {
  const { t } = useTranslation()
  return (
    <EmptyState
      icon={ShieldX}
      titleAs="h1"
      className="min-h-[60vh]"
      title={t('errors.forbiddenTitle')}
      description={t('errors.forbiddenDescription')}
      action={
        <Button asChild variant="outline">
          <Link to="/">{t('errors.backHome')}</Link>
        </Button>
      }
    />
  )
}
