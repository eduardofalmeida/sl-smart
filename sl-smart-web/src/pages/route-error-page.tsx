import { useEffect } from 'react'
import { AlertOctagon } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { isRouteErrorResponse, useRouteError } from 'react-router-dom'
import { EmptyState } from '@/components/feedback/empty-state'
import { Button } from '@/components/ui/button'
import { NotFoundPage } from './not-found-page'

export function RouteErrorPage() {
  const { t } = useTranslation()
  const error = useRouteError()

  useEffect(() => {
    if (!isRouteErrorResponse(error)) {
      console.error('Erro não tratado na rota', error)
    }
  }, [error])

  if (isRouteErrorResponse(error) && error.status === 404) {
    return <NotFoundPage />
  }

  return (
    <EmptyState
      icon={AlertOctagon}
      title={t('errors.unexpectedTitle')}
      description={t('errors.unexpectedDescription')}
      className="min-h-dvh"
      action={
        <Button onClick={() => window.location.assign('/')}>{t('errors.backHome')}</Button>
      }
    />
  )
}
