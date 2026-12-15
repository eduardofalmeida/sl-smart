import { RefreshCw } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api/api-error'

interface QueryErrorProps {
  error: unknown
  onRetry: () => void
  retrying?: boolean
  title?: string
}

/** Falha ao carregar dados do servidor, com opção de tentar novamente. */
export function QueryError({ error, onRetry, retrying, title }: QueryErrorProps) {
  const { t } = useTranslation()
  return (
    <Alert variant="destructive" title={title ?? t('errors.loadFailed')}>
      <p>{ApiError.from(error).message}</p>
      <Button variant="outline" size="sm" className="mt-3" onClick={onRetry} loading={retrying}>
        <RefreshCw aria-hidden="true" />
        {t('common.retry')}
      </Button>
    </Alert>
  )
}
