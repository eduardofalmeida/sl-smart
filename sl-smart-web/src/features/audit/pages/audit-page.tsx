import * as React from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { endOfDay, parseISO, startOfDay } from 'date-fns'
import { Eye, X } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { formatDateTime } from '@/lib/format'
import { AUDIT_ACTIONS, auditApi, auditKeys, type AuditLog } from '../api/audit-api'

const ALL = 'ALL'
const DENIED_ACTIONS = new Set(['LOGIN_FAILED', 'ACCOUNT_LOCKED', 'REFRESH_TOKEN_REUSE', 'ACCESS_DENIED', 'STORE_ACCESS_DENIED', 'CROSS_TENANT_ACCESS'])

interface DateRange {
  from: string
  to: string
}

/** Datas do filtro (dia local) convertidas para instantes UTC aceitos pela API. */
function toInstantFilters(range: DateRange) {
  return {
    from: range.from ? startOfDay(parseISO(range.from)).toISOString() : undefined,
    to: range.to ? endOfDay(parseISO(range.to)).toISOString() : undefined,
  }
}

function JsonBlock({ label, value }: { label: string; value: unknown }) {
  if (value === undefined || value === null) return null
  return (
    <div className="grid gap-1">
      <h3 className="text-sm font-semibold">{label}</h3>
      <pre className="max-h-64 overflow-auto rounded-lg bg-muted p-3 text-xs">{JSON.stringify(value, null, 2)}</pre>
    </div>
  )
}

function AuditDetail({ entry, onClose }: { entry: AuditLog | null; onClose: () => void }) {
  const { t } = useTranslation()
  const actionLabel = (action: string) => t(`audit.actions.${action}`, { defaultValue: action })
  return (
    <Dialog open={entry !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>{entry ? actionLabel(entry.action) : ''}</DialogTitle>
          <DialogDescription>{formatDateTime(entry?.createdAt)}</DialogDescription>
        </DialogHeader>
        {entry && (
          <div className="grid gap-4">
            <dl className="grid gap-3 text-sm sm:grid-cols-2">
              <div>
                <dt className="text-xs text-muted-foreground">{t('audit.actor')}</dt>
                <dd className="break-all">{entry.actorEmail ?? t(`audit.actorTypes.${entry.actorType}`, { defaultValue: entry.actorType })}</dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">{t('audit.entity')}</dt>
                <dd className="break-all">{[entry.entityType, entry.entityId].filter(Boolean).join(' · ') || '—'}</dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">{t('audit.ipAddress')}</dt>
                <dd>{entry.ipAddress ?? '—'}</dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">{t('audit.requestId')}</dt>
                <dd className="break-all">{entry.requestId ?? '—'}</dd>
              </div>
              {entry.reason && (
                <div className="sm:col-span-2">
                  <dt className="text-xs text-muted-foreground">{t('audit.reason')}</dt>
                  <dd className="break-words">{entry.reason}</dd>
                </div>
              )}
            </dl>
            <JsonBlock label={t('audit.oldValue')} value={entry.oldValue} />
            <JsonBlock label={t('audit.newValue')} value={entry.newValue} />
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}

export function AuditPage() {
  const { t } = useTranslation()
  const [action, setAction] = React.useState<string>(ALL)
  const [range, setRange] = React.useState<DateRange>({ from: '', to: '' })
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [selected, setSelected] = React.useState<AuditLog | null>(null)
  const fromId = React.useId()
  const toId = React.useId()

  const filters = { action: action === ALL ? undefined : action, ...toInstantFilters(range) }
  const pageParams = { page, size }
  const query = useQuery({
    queryKey: auditKeys.list(filters, pageParams),
    queryFn: () => auditApi.list(filters, pageParams),
    placeholderData: keepPreviousData,
  })
  const actionLabel = (code: string) => t(`audit.actions.${code}`, { defaultValue: code })

  const updateRange = (patch: Partial<DateRange>) => {
    setRange((current) => ({ ...current, ...patch }))
    setPage(0)
  }

  const columns: ColumnDef<AuditLog, unknown>[] = [
    { header: t('audit.date'), accessorKey: 'createdAt', cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.createdAt)}</span> },
    {
      header: t('audit.action'),
      accessorKey: 'action',
      cell: ({ row }) => (
        <Badge variant={DENIED_ACTIONS.has(row.original.action) ? 'destructive' : 'secondary'}>{actionLabel(row.original.action)}</Badge>
      ),
    },
    {
      header: t('audit.actor'),
      accessorKey: 'actorEmail',
      cell: ({ row }) =>
        row.original.actorEmail ?? t(`audit.actorTypes.${row.original.actorType}`, { defaultValue: row.original.actorType }),
    },
    { header: t('audit.entity'), accessorKey: 'entityType', cell: ({ row }) => row.original.entityType ?? '—' },
    {
      id: 'details',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <Button variant="ghost" size="sm" onClick={() => setSelected(row.original)}>
            <Eye aria-hidden="true" />
            {t('audit.details')}
          </Button>
        </div>
      ),
    },
  ]

  const hasFilters = action !== ALL || range.from !== '' || range.to !== ''

  return (
    <div className="grid gap-6">
      <PageHeader title={t('audit.title')} description={t('audit.description')} />
      <div className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end">
        <div className="grid gap-2">
          <Label id={`${fromId}-action`}>{t('audit.action')}</Label>
          <Select
            value={action}
            onValueChange={(value) => {
              setAction(value)
              setPage(0)
            }}
          >
            <SelectTrigger className="w-full sm:w-64" aria-labelledby={`${fromId}-action`}>
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL}>{t('audit.allActions')}</SelectItem>
              {AUDIT_ACTIONS.map((code) => (
                <SelectItem key={code} value={code}>
                  {actionLabel(code)}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className="grid gap-2">
          <Label htmlFor={fromId}>{t('audit.from')}</Label>
          <Input id={fromId} type="date" value={range.from} max={range.to || undefined} onChange={(event) => updateRange({ from: event.target.value })} />
        </div>
        <div className="grid gap-2">
          <Label htmlFor={toId}>{t('audit.to')}</Label>
          <Input id={toId} type="date" value={range.to} min={range.from || undefined} onChange={(event) => updateRange({ to: event.target.value })} />
        </div>
        {hasFilters && (
          <Button
            variant="ghost"
            size="sm"
            className="sm:ml-auto"
            onClick={() => {
              setAction(ALL)
              setRange({ from: '', to: '' })
              setPage(0)
            }}
          >
            <X aria-hidden="true" />
            {t('common.clearFilters')}
          </Button>
        )}
      </div>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(entry) => entry.id}
          loading={query.isPending}
          emptyTitle={t('audit.empty')}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(entry) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex min-w-0 flex-col gap-1">
                <Badge variant={DENIED_ACTIONS.has(entry.action) ? 'destructive' : 'secondary'} className="w-fit">
                  {actionLabel(entry.action)}
                </Badge>
                <span className="truncate text-sm">{entry.actorEmail ?? entry.actorType}</span>
                <span className="text-xs text-muted-foreground tabular-nums">{formatDateTime(entry.createdAt)}</span>
              </div>
              <Button variant="ghost" size="icon-sm" onClick={() => setSelected(entry)} aria-label={t('audit.details')}>
                <Eye aria-hidden="true" />
              </Button>
            </div>
          )}
        />
      )}
      <AuditDetail entry={selected} onClose={() => setSelected(null)} />
    </div>
  )
}
