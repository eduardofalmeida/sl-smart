import { format, parseISO } from 'date-fns'
import { ptBR } from 'date-fns/locale'
import { RefreshCw } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, Navigate } from 'react-router-dom'
import { DashboardRoute } from '@/app/lazy-routes'
import { PageHeader } from '@/components/layout/page-header'
import { SectionHeading } from '@/components/layout/section-heading'
import { Alert } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { useSystemStatus } from '@/features/system/hooks/use-system-status'
import { ApiError } from '@/lib/api/api-error'
import { useNavItems } from '@/navigation/use-nav-items'
import { SetupChecklistCard } from '../components/setup-checklist-card'

function SystemStatusCard() {
  const { t } = useTranslation()
  const { data, error, isPending, isError, refetch, isFetching } = useSystemStatus()

  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between gap-3">
        <CardTitle>{t('system.statusTitle')}</CardTitle>
        {!isPending && (
          <Badge variant={isError ? 'destructive' : 'success'}>{isError ? t('system.offline') : t('system.online')}</Badge>
        )}
      </CardHeader>
      <CardContent>
        {isPending && (
          <div className="grid gap-3 sm:grid-cols-3" aria-label={t('system.checking')}>
            <Skeleton className="h-14" />
            <Skeleton className="h-14" />
            <Skeleton className="h-14" />
          </div>
        )}
        {isError && (
          <Alert variant="destructive" title={t('system.offline')}>
            <p>{ApiError.from(error).message}</p>
            <Button variant="outline" size="sm" className="mt-3" onClick={() => refetch()} loading={isFetching}>
              <RefreshCw aria-hidden="true" />
              {t('common.retry')}
            </Button>
          </Alert>
        )}
        {data && !isError && (
          <dl className="grid gap-3 sm:grid-cols-3">
            <div className="rounded-lg bg-muted/60 p-3">
              <dt className="text-xs text-muted-foreground">{t('system.version')}</dt>
              <dd className="mt-1 font-semibold tabular-nums">{data.version}</dd>
            </div>
            <div className="rounded-lg bg-muted/60 p-3">
              <dt className="text-xs text-muted-foreground">{t('system.serverTime')}</dt>
              <dd className="mt-1 font-semibold tabular-nums">
                {format(parseISO(data.serverTime), "dd/MM/yyyy 'às' HH:mm:ss", { locale: ptBR })}
              </dd>
            </div>
            <div className="rounded-lg bg-muted/60 p-3">
              <dt className="text-xs text-muted-foreground">{t('system.latency')}</dt>
              <dd className="mt-1 font-semibold tabular-nums">{data.latencyMs} ms</dd>
            </div>
          </dl>
        )}
      </CardContent>
    </Card>
  )
}

export function LandingPage() {
  const { can, isPlatformAdmin } = useAuthorization()
  if (isPlatformAdmin) return <Navigate to="/plataforma" replace />
  if (can(PERMISSIONS.reportsView)) return <DashboardRoute />
  return <HomePage />
}

export function HomePage() {
  const { t } = useTranslation()
  const shortcuts = useNavItems().filter((item) => item.group === 'operation' && item.to !== '/')

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('home.title')} description={t('home.subtitle')} />
      <SetupChecklistCard />
      {shortcuts.length > 0 ? (
        <section className="grid gap-3" aria-label={t('home.shortcutsTitle')}>
          <SectionHeading title={t('home.shortcutsTitle')} />
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {shortcuts.map((item) => {
              const Icon = item.icon
              return (
                <Link
                  key={item.to}
                  to={item.to}
                  className="flex items-center gap-3 rounded-lg border bg-card p-4 transition-colors hover:bg-accent"
                >
                  <span className="flex size-10 items-center justify-center rounded-lg bg-muted text-foreground">
                    <Icon className="size-5" aria-hidden="true" />
                  </span>
                  <span className="font-medium">{t(item.labelKey)}</span>
                </Link>
              )
            })}
          </div>
        </section>
      ) : null}
      <SystemStatusCard />
    </div>
  )
}
