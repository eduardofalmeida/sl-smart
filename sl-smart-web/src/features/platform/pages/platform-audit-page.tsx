import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { DataTable } from '@/components/data-table/data-table'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { formatDateTime } from '@/lib/format'
import { platformApi, platformKeys, type PlatformAuditEntry } from '../api/platform-api'

const DENIED = new Set(['LOGIN_FAILED', 'ACCOUNT_LOCKED', 'REFRESH_TOKEN_REUSE', 'ACCESS_DENIED'])

export function PlatformAuditPage() {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const pageParams = { page, size, sort: 'createdAt,desc' }
  const query = useQuery({
    queryKey: platformKeys.audit(pageParams),
    queryFn: () => platformApi.audit(pageParams),
    placeholderData: keepPreviousData,
  })
  const actionLabel = (action: string) => t(`audit.actions.${action}`, { defaultValue: action })

  const columns: ColumnDef<PlatformAuditEntry, unknown>[] = [
    {
      header: t('audit.date'),
      accessorKey: 'createdAt',
      cell: ({ row }) => <span className="tabular-nums">{formatDateTime(row.original.createdAt)}</span>,
    },
    {
      header: t('audit.action'),
      accessorKey: 'action',
      cell: ({ row }) => (
        <Badge variant={DENIED.has(row.original.action) ? 'destructive' : 'secondary'}>{actionLabel(row.original.action)}</Badge>
      ),
    },
    {
      header: t('audit.actor'),
      accessorKey: 'actorEmail',
      cell: ({ row }) =>
        row.original.actorEmail ?? t(`audit.actorTypes.${row.original.actorType}`, { defaultValue: row.original.actorType }),
    },
    {
      header: t('platform.company'),
      accessorKey: 'tenantName',
      cell: ({ row }) =>
        row.original.tenantId ? (
          <Link className="underline-offset-4 hover:underline" to={`/plataforma/empresas/${row.original.tenantId}`}>
            {row.original.tenantName ?? t('platform.company')}
          </Link>
        ) : (
          '—'
        ),
    },
    {
      header: t('audit.reason'),
      accessorKey: 'reason',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => row.original.reason ?? '—',
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader title={t('platform.auditTitle')} description={t('platform.auditDescription')} />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('platform.auditEmpty')}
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
        />
      )}
    </div>
  )
}
