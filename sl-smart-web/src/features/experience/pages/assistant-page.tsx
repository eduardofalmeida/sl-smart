import * as React from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toastApiError } from '@/lib/toast-api-error'
import { EmptyState } from '@/components/feedback/empty-state'
import { QueryError } from '@/components/feedback/query-error'
import { SectionHeading } from '@/components/layout/section-heading'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { experienceApi, experienceKeys, type AssistantAnswer } from '../api/experience-api'

export function AssistantPage() {
  const { t } = useTranslation()
  const [answer, setAnswer] = React.useState<AssistantAnswer | null>(null)
  const [prompt, setPrompt] = React.useState('')
  const queries = useQuery({ queryKey: experienceKeys.queries, queryFn: experienceApi.queries })
  const ask = useMutation({
    mutationFn: (payload: { key?: string; prompt?: string }) => experienceApi.ask(payload),
    onSuccess: setAnswer,
    onError: (error) => toastApiError(error),
  })

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('experience.assistantTitle')} description={t('experience.assistantDescription')} />
      {queries.isError ? <QueryError error={queries.error} onRetry={() => void queries.refetch()} /> : null}
      <div className="flex flex-wrap gap-2">
        {(queries.data ?? []).map((query) => (
          <Button
            key={query.key}
            variant={answer?.key === query.key ? 'default' : 'outline'}
            disabled={ask.isPending}
            onClick={() => ask.mutate({ key: query.key })}
          >
            {query.title}
          </Button>
        ))}
      </div>
      <form
        className="grid max-w-xl gap-2"
        onSubmit={(event) => {
          event.preventDefault()
          if (!prompt.trim()) return
          ask.mutate({ prompt: prompt.trim() })
        }}
      >
        <Label htmlFor="assistant-prompt">{t('experience.assistantPrompt')}</Label>
        <p className="text-xs text-muted-foreground">{t('experience.assistantPromptHint')}</p>
        <div className="flex gap-2">
          <Input
            id="assistant-prompt"
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder={t('experience.assistantPlaceholder')}
          />
          <Button type="submit" loading={ask.isPending} disabled={!prompt.trim()}>
            {t('experience.assistantAsk')}
          </Button>
        </div>
      </form>
      {answer ? (
        <section className="rounded-lg border bg-card p-4">
          <SectionHeading title={answer.title} />
          <AnswerData data={answer.data} />
        </section>
      ) : (
        <EmptyState title={t('experience.assistantEmpty')} />
      )}
    </div>
  )
}

function AnswerData({ data }: { data: Record<string, unknown> }) {
  const entries = Object.entries(data)
  if (entries.length === 0) return null
  return (
    <dl className="mt-3 grid gap-2 sm:grid-cols-2">
      {entries.map(([key, value]) => (
        <div key={key} className="rounded-lg bg-muted/60 p-3">
          <dt className="text-xs text-muted-foreground">{key}</dt>
          <dd className="mt-1 font-semibold break-words">{formatAnswerValue(value)}</dd>
        </div>
      ))}
    </dl>
  )
}

function formatAnswerValue(value: unknown): string {
  if (value === null || value === undefined || value === '') return '—'
  if (typeof value === 'object') return JSON.stringify(value)
  return String(value)
}
