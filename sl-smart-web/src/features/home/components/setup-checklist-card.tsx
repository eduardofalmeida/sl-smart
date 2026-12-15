import * as React from 'react'
import { CheckCircle2, Circle, Rocket, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useSetupChecklist } from '../hooks/use-setup-checklist'
import { readDismissed, writeDismissed, type SetupStepId } from '../lib/setup-checklist'

const STEP_TITLE: Record<SetupStepId, string> = {
  store: 'setup.stepStore',
  company: 'setup.stepCompany',
  products: 'setup.stepProducts',
  delivery: 'setup.stepDelivery',
  cash: 'setup.stepCash',
}

const STEP_HINT: Record<SetupStepId, string> = {
  store: 'setup.hintStore',
  company: 'setup.hintCompany',
  products: 'setup.hintProducts',
  delivery: 'setup.hintDelivery',
  cash: 'setup.hintCash',
}

export function SetupChecklistCard() {
  const { t } = useTranslation()
  const checklist = useSetupChecklist()
  const scope = `${checklist.tenantId ?? ''}:${checklist.storeId ?? ''}`
  const [session, setSession] = React.useState(() => ({ scope: '', dismissed: false }))
  if (session.scope !== scope) {
    setSession({
      scope,
      dismissed: checklist.tenantId && checklist.storeId
        ? readDismissed(checklist.tenantId, checklist.storeId)
        : false,
    })
  }
  const dismissed = session.scope === scope && session.dismissed

  if (!checklist.enabled) return null
  if (dismissed && !checklist.complete) return null
  if (checklist.complete && dismissed) return null

  const dismiss = () => {
    if (checklist.tenantId && checklist.storeId) {
      writeDismissed(checklist.tenantId, checklist.storeId, true)
    }
    setSession({ scope, dismissed: true })
  }

  if (checklist.loading) {
    return (
      <Card aria-busy="true" aria-label={t('setup.loading')}>
        <CardHeader>
          <Skeleton className="h-6 w-48" />
          <Skeleton className="h-4 w-72" />
        </CardHeader>
        <CardContent className="grid gap-3">
          <Skeleton className="h-2 w-full" />
          <Skeleton className="h-14 w-full" />
          <Skeleton className="h-14 w-full" />
        </CardContent>
      </Card>
    )
  }

  if (checklist.complete) {
    return (
      <Card className="border-success/30 bg-success/5">
        <CardHeader className="flex-row items-start justify-between gap-3 space-y-0">
          <div className="grid gap-1">
            <CardTitle className="flex items-center gap-2 text-base">
              <CheckCircle2 className="size-5 text-success" aria-hidden="true" />
              {t('setup.completeTitle')}
            </CardTitle>
            <CardDescription>{t('setup.completeDescription')}</CardDescription>
          </div>
          <Button type="button" variant="ghost" size="icon" onClick={dismiss} aria-label={t('setup.dismiss')}>
            <X aria-hidden="true" />
          </Button>
        </CardHeader>
        <CardContent className="flex flex-wrap gap-2">
          <Button asChild>
            <Link to="/pdv">{t('setup.openPdv')}</Link>
          </Button>
          {checklist.storeSlug ? (
            <Button variant="outline" asChild>
              <Link to={`/loja/${checklist.storeSlug}`} target="_blank" rel="noreferrer">
                {t('setup.openStorefront')}
              </Link>
            </Button>
          ) : null}
        </CardContent>
      </Card>
    )
  }

  const percent = checklist.total === 0 ? 0 : Math.round((checklist.doneCount / checklist.total) * 100)

  return (
    <Card>
      <CardHeader className="flex-row items-start justify-between gap-3 space-y-0">
        <div className="grid gap-1">
          <CardTitle className="flex items-center gap-2 text-base">
            <Rocket className="size-5 text-primary" aria-hidden="true" />
            {t('setup.title')}
          </CardTitle>
          <CardDescription>{t('setup.description')}</CardDescription>
        </div>
        <Button type="button" variant="ghost" size="icon" onClick={dismiss} aria-label={t('setup.dismiss')}>
          <X aria-hidden="true" />
        </Button>
      </CardHeader>
      <CardContent className="grid gap-4">
        <div className="grid gap-2">
          <div className="flex items-center justify-between text-sm">
            <span className="text-muted-foreground">
              {t('setup.progress', { done: checklist.doneCount, total: checklist.total })}
            </span>
            <span className="font-medium tabular-nums">{percent}%</span>
          </div>
          <div
            className="h-2 overflow-hidden rounded-full bg-muted"
            role="progressbar"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={percent}
            aria-label={t('setup.progress', { done: checklist.doneCount, total: checklist.total })}
          >
            <div className="h-full rounded-full bg-primary transition-[width]" style={{ width: `${percent}%` }} />
          </div>
        </div>

        <ol className="grid gap-2">
          {checklist.steps.map((step) => {
            const Icon = step.done ? CheckCircle2 : Circle
            return (
              <li key={step.id}>
                <Link
                  to={step.to}
                  className="flex items-start gap-3 rounded-lg border bg-card px-3 py-3 transition-colors hover:bg-muted/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                >
                  <Icon
                    className={`mt-0.5 size-5 shrink-0 ${step.done ? 'text-success' : 'text-muted-foreground'}`}
                    aria-hidden="true"
                  />
                  <span className="grid min-w-0 flex-1 gap-0.5">
                    <span className={`text-sm font-medium ${step.done ? 'text-muted-foreground line-through' : ''}`}>
                      {t(STEP_TITLE[step.id])}
                      <span className="sr-only">
                        {step.done ? t('setup.done') : t('setup.pending')}
                      </span>
                    </span>
                    {!step.done ? (
                      <span className="text-xs text-muted-foreground">{t(STEP_HINT[step.id])}</span>
                    ) : null}
                  </span>
                  {!step.done ? (
                    <span className="shrink-0 self-center text-xs font-medium text-primary">
                      {t('setup.configure')}
                    </span>
                  ) : null}
                </Link>
              </li>
            )
          })}
        </ol>

        {checklist.next ? (
          <Button asChild className="w-full sm:w-auto">
            <Link to={checklist.next.to}>
              {t('setup.continue', { step: t(STEP_TITLE[checklist.next.id]) })}
            </Link>
          </Button>
        ) : null}
      </CardContent>
    </Card>
  )
}
