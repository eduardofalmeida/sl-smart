import * as React from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Alert } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { fiscalApi, fiscalKeys, type FiscalDocument, type FiscalKind, type FiscalStatus } from '../api/fiscal-api'

const KINDS: FiscalKind[] = ['NFCE', 'SAT', 'NFE']

export function FiscalPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.financeManage)
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [saleId, setSaleId] = React.useState('')
  const [kind, setKind] = React.useState<FiscalKind>('NFCE')
  const [unusedNumber, setUnusedNumber] = React.useState('1')
  const [unusedSeries, setUnusedSeries] = React.useState('1')
  const [cancelling, setCancelling] = React.useState<FiscalDocument | null>(null)
  const [reason, setReason] = React.useState('')
  const pageParams = { page, size, sort: 'createdAt,desc' }

  const provider = useQuery({ queryKey: fiscalKeys.provider, queryFn: fiscalApi.provider })
  const documents = useQuery({
    queryKey: fiscalKeys.list(pageParams),
    queryFn: () => fiscalApi.list(pageParams),
    placeholderData: keepPreviousData,
  })

  const issue = useMutation({
    mutationFn: () => fiscalApi.issue({ saleId: saleId.trim(), kind }),
    onSuccess: async (doc) => {
      setSaleId('')
      await queryClient.invalidateQueries({ queryKey: ['fiscal'] })
      toast.success(doc.mock ? t('fiscal.issuedMock') : t('fiscal.issued'))
    },
    onError: (error) => toastApiError(error),
  })
  const unused = useMutation({
    mutationFn: () => fiscalApi.unused({
      kind,
      number: Number(unusedNumber),
      series: Number(unusedSeries),
    }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['fiscal'] })
      toast.success(t('fiscal.unusedCreated'))
    },
    onError: (error) => toastApiError(error),
  })

  const columns: ColumnDef<FiscalDocument, unknown>[] = [
    { header: t('fiscal.kind'), cell: ({ row }) => <Badge variant="outline">{row.original.kind}</Badge> },
    { header: t('fiscal.number'), accessorKey: 'number' },
    { header: t('fiscal.series'), accessorKey: 'series', meta: { hideBelow: 'lg' } },
    { header: t('common.status'), cell: ({ row }) => <FiscalStatusBadge status={row.original.status} /> },
    {
      header: t('fiscal.validity'),
      meta: { hideBelow: 'xl' },
      cell: ({ row }) => (row.original.valid ? t('fiscal.valid') : t('fiscal.invalid')),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end gap-2">
          <Button size="sm" variant="outline" onClick={() => void downloadPdf(row.original.id)}>
            {t('fiscal.pdf')}
          </Button>
          {canManage && row.original.status === 'ISSUED' ? (
            <Button size="sm" variant="outline" onClick={() => setCancelling(row.original)}>
              {t('fiscal.cancel')}
            </Button>
          ) : null}
        </div>
      ),
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('fiscal.title')} description={t('fiscal.description')} />
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <span className="text-muted-foreground">{t('fiscal.provider')}: {provider.data?.provider ?? '—'}</span>
        {provider.data ? (
          <>
            <Badge variant={provider.data.homologated ? 'success' : 'warning'}>
              {provider.data.homologated ? t('fiscal.homologated') : t('fiscal.notHomologated')}
            </Badge>
            <Badge variant={provider.data.certificateConfigured ? 'success' : 'secondary'}>
              {provider.data.certificateConfigured ? t('fiscal.certificateOk') : t('fiscal.certificateMissing')}
            </Badge>
          </>
        ) : null}
      </div>
      {provider.data?.message ? (
        <Alert variant="warning">{provider.data.message}</Alert>
      ) : provider.data?.provider === 'mock' ? (
        <Alert variant="warning">{t('fiscal.mockWarning')}</Alert>
      ) : null}
      {canManage ? (
        <div className="grid gap-4 rounded-lg border p-4 md:grid-cols-2">
          <form
            className="grid gap-3"
            onSubmit={(event) => {
              event.preventDefault()
              issue.mutate()
            }}
          >
            <h2 className="text-sm font-semibold">{t('fiscal.issue')}</h2>
            <div className="grid gap-2">
              <Label htmlFor="fiscal-sale">{t('fiscal.saleId')}</Label>
              <Input id="fiscal-sale" value={saleId} onChange={(e) => setSaleId(e.target.value)} required />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="fiscal-kind">{t('fiscal.kind')}</Label>
              <NativeSelect
                id="fiscal-kind"
                value={kind}
                onChange={(e) => setKind(e.target.value as FiscalKind)}
              >
                {KINDS.map((item) => (
                  <option key={item} value={item}>{item}</option>
                ))}
              </NativeSelect>
            </div>
            <Button type="submit" loading={issue.isPending} disabled={!saleId.trim()}>{t('fiscal.issue')}</Button>
          </form>
          <form
            className="grid gap-3"
            onSubmit={(event) => {
              event.preventDefault()
              unused.mutate()
            }}
          >
            <h2 className="text-sm font-semibold">{t('fiscal.unused')}</h2>
            <div className="grid gap-2">
              <Label htmlFor="fiscal-unused-number">{t('fiscal.number')}</Label>
              <Input id="fiscal-unused-number" type="number" min={1} value={unusedNumber}
                onChange={(e) => setUnusedNumber(e.target.value)} required />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="fiscal-unused-series">{t('fiscal.series')}</Label>
              <Input id="fiscal-unused-series" type="number" min={1} value={unusedSeries}
                onChange={(e) => setUnusedSeries(e.target.value)} required />
            </div>
            <Button type="submit" variant="outline" loading={unused.isPending}>{t('fiscal.unused')}</Button>
          </form>
        </div>
      ) : null}
      {documents.isError ? (
        <QueryError error={documents.error} onRetry={() => void documents.refetch()} />
      ) : (
        <DataTable
          columns={columns}
          data={documents.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={documents.isPending}
          emptyTitle={t('fiscal.empty')}
          pagination={{
            page,
            pageSize: size,
            totalElements: documents.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(document) => (
            <RecordCard
              title={`${document.kind} ${document.number ?? ''}`}
              action={
                <div className="flex flex-col gap-2">
                  <Button size="sm" variant="outline" onClick={() => void downloadPdf(document.id)}>
                    {t('fiscal.pdf')}
                  </Button>
                  {canManage && document.status === 'ISSUED' ? (
                    <Button size="sm" variant="outline" onClick={() => setCancelling(document)}>
                      {t('fiscal.cancel')}
                    </Button>
                  ) : null}
                </div>
              }
            >
              <FiscalStatusBadge status={document.status} />
              <span>{document.valid ? t('fiscal.valid') : t('fiscal.invalid')}</span>
            </RecordCard>
          )}
        />
      )}
      <Dialog
        open={!!cancelling}
        onOpenChange={(open) => {
          if (!open) {
            setCancelling(null)
            setReason('')
          }
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>{t('fiscal.cancelTitle')}</DialogTitle>
            <DialogDescription>{t('fiscal.cancelDescription')}</DialogDescription>
          </DialogHeader>
          <div className="grid gap-2">
            <Label htmlFor="fiscal-reason">{t('fiscal.reason')}</Label>
            <Input id="fiscal-reason" value={reason} onChange={(e) => setReason(e.target.value)} required />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCancelling(null)}>{t('common.cancel')}</Button>
            <Button
              disabled={!reason.trim()}
              onClick={() => {
                if (!cancelling || !reason.trim()) return
                void fiscalApi.cancel(cancelling.id, reason.trim()).then(async () => {
                  await queryClient.invalidateQueries({ queryKey: ['fiscal'] })
                  toast.success(t('fiscal.cancelled'))
                  setCancelling(null)
                  setReason('')
                }).catch((error) => toastApiError(error))
              }}
            >
              {t('fiscal.cancel')}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

function FiscalStatusBadge({ status }: { status: FiscalStatus }) {
  const { t } = useTranslation()
  const variant = status === 'ISSUED' ? 'success' : status === 'UNUSED' ? 'secondary' : 'destructive'
  return <Badge variant={variant}>{t(`fiscal.statuses.${status}`)}</Badge>
}

async function downloadPdf(id: string) {
  const blob = await fiscalApi.pdf(id)
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `fiscal-${id}.pdf`
  link.click()
  URL.revokeObjectURL(url)
}
