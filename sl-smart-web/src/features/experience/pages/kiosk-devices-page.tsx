import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Ban, Copy, Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatDateTime } from '@/lib/format'
import { toastApiError } from '@/lib/toast-api-error'
import { experienceApi, experienceKeys, type KioskDevice } from '../api/experience-api'

function kioskUrl(token: string) {
  return `${window.location.origin}/totem/${token}`
}

/** Totens da loja: gerar link (mostrado uma vez) e revogar (D-129). */
export function KioskDevicesPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const nameId = React.useId()
  const linkId = React.useId()
  const [creating, setCreating] = React.useState(false)
  const [name, setName] = React.useState('')
  const [created, setCreated] = React.useState<KioskDevice | null>(null)
  const [revoking, setRevoking] = React.useState<KioskDevice | null>(null)
  const devices = useQuery({ queryKey: experienceKeys.kioskDevices, queryFn: experienceApi.kioskDevices })
  const create = useMutation({
    mutationFn: () => experienceApi.createKioskDevice(name.trim()),
    onSuccess: async (device) => {
      await queryClient.invalidateQueries({ queryKey: experienceKeys.kioskDevices })
      setCreating(false)
      setName('')
      setCreated(device)
    },
    onError: (error) => toastApiError(error),
  })
  const revoke = async (device: KioskDevice) => {
    try {
      await experienceApi.revokeKioskDevice(device.id)
      await queryClient.invalidateQueries({ queryKey: experienceKeys.kioskDevices })
      toast.success(t('kiosk.devices.revoked', { name: device.name }))
    } catch (error) {
      toastApiError(error)
    }
  }
  const copy = (url: string) => {
    void navigator.clipboard.writeText(url).then(
      () => toast.success(t('kiosk.devices.copied')),
      () => toast.error(t('kiosk.devices.copyFailed')),
    )
  }

  const status = (device: KioskDevice) => (
    <Badge variant={device.active ? 'success' : 'secondary'}>{device.active ? t('common.active') : t('kiosk.devices.revokedBadge')}</Badge>
  )
  const columns: ColumnDef<KioskDevice, unknown>[] = [
    { header: t('common.name'), accessorKey: 'name', cell: ({ row }) => <span className="font-medium">{row.original.name}</span> },
    { header: t('common.status'), cell: ({ row }) => status(row.original) },
    { header: t('kiosk.devices.lastUsed'), cell: ({ row }) => (row.original.lastUsedAt ? formatDateTime(row.original.lastUsedAt) : t('kiosk.devices.never')) },
    { header: t('kiosk.devices.createdAt'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatDateTime(row.original.createdAt) },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) =>
        row.original.active ? (
          <div className="flex justify-end">
            <Button variant="ghost" size="sm" onClick={() => setRevoking(row.original)} aria-label={t('kiosk.devices.revokeFor', { name: row.original.name })}>
              <Ban aria-hidden="true" />
              {t('kiosk.devices.revoke')}
            </Button>
          </div>
        ) : null,
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('kiosk.devices.title')}
        description={t('kiosk.devices.description')}
        actions={
          <Button onClick={() => setCreating(true)}>
            <Plus aria-hidden="true" />
            {t('kiosk.devices.new')}
          </Button>
        }
      />
      {devices.isError ? (
        <QueryError error={devices.error} onRetry={() => devices.refetch()} retrying={devices.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={devices.data ?? []}
          getRowId={(device) => device.id}
          loading={devices.isPending}
          emptyTitle={t('kiosk.devices.empty')}
          renderMobileCard={(device) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{device.name}</span>
                <span className="text-xs text-muted-foreground">
                  {t('kiosk.devices.lastUsed')}: {device.lastUsedAt ? formatDateTime(device.lastUsedAt) : t('kiosk.devices.never')}
                </span>
                {status(device)}
              </div>
              {device.active ? (
                <Button variant="outline" size="sm" onClick={() => setRevoking(device)} aria-label={t('kiosk.devices.revokeFor', { name: device.name })}>
                  {t('kiosk.devices.revoke')}
                </Button>
              ) : null}
            </div>
          )}
        />
      )}
      <Dialog open={creating} onOpenChange={setCreating}>
        <DialogContent>
          <form
            noValidate
            className="grid gap-4"
            onSubmit={(event) => {
              event.preventDefault()
              if (name.trim()) create.mutate()
            }}
          >
            <DialogHeader>
              <DialogTitle>{t('kiosk.devices.new')}</DialogTitle>
              <DialogDescription>{t('kiosk.devices.newDescription')}</DialogDescription>
            </DialogHeader>
            <div className="grid gap-1.5">
              <Label htmlFor={nameId}>{t('common.name')}</Label>
              <Input id={nameId} value={name} maxLength={80} placeholder={t('kiosk.devices.namePlaceholder')} onChange={(event) => setName(event.target.value)} />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setCreating(false)}>{t('common.cancel')}</Button>
              <Button type="submit" disabled={!name.trim()} loading={create.isPending}>{t('kiosk.devices.generate')}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
      <Dialog open={created !== null} onOpenChange={(open) => !open && setCreated(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{t('kiosk.devices.linkTitle', { name: created?.name ?? '' })}</DialogTitle>
            <DialogDescription>{t('kiosk.devices.linkDescription')}</DialogDescription>
          </DialogHeader>
          {created?.token ? (
            <div className="grid gap-1.5">
              <Label htmlFor={linkId}>{t('kiosk.devices.link')}</Label>
              <div className="flex gap-2">
                <Input id={linkId} readOnly value={kioskUrl(created.token)} onFocus={(event) => event.currentTarget.select()} />
                <Button type="button" variant="outline" onClick={() => copy(kioskUrl(created.token ?? ''))}>
                  <Copy aria-hidden="true" />
                  {t('kiosk.devices.copy')}
                </Button>
              </div>
            </div>
          ) : null}
          <DialogFooter>
            <Button onClick={() => setCreated(null)}>{t('common.close')}</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      <ConfirmDialog
        open={revoking !== null}
        onOpenChange={(open) => !open && setRevoking(null)}
        title={t('kiosk.devices.revokeTitle')}
        description={t('kiosk.devices.revokeDescription', { name: revoking?.name ?? '' })}
        destructive
        confirmLabel={t('kiosk.devices.revoke')}
        onConfirm={() => (revoking ? revoke(revoking) : undefined)}
      />
    </div>
  )
}
