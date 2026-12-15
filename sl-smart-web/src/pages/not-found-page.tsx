import { Compass } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { EmptyState } from '@/components/feedback/empty-state'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  const { t } = useTranslation()
  return (
    <EmptyState
      icon={Compass}
      titleAs="h1"
      title={t('errors.notFoundTitle')}
      description={t('errors.notFoundDescription')}
      className="min-h-[60vh]"
      action={
        <Button asChild>
          <Link to="/">{t('errors.backHome')}</Link>
        </Button>
      }
    />
  )
}
