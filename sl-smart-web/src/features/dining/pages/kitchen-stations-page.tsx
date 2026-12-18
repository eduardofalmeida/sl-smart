import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Power, PowerOff, Save } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Form } from '@/components/ui/form'
import { TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { reportFormError } from '@/lib/forms'
import { diningKeys, kitchenApi, type KitchenStation } from '../api/dining-api'

interface StationForm {
  name: string
  code: string
  alertAfterMinutes: string
  sortOrder: string
}

const FIELDS = ['name', 'code', 'alertAfterMinutes', 'sortOrder'] as const

function StationActions({ station, onEdit, onToggle }: { station: KitchenStation; onEdit: () => void; onToggle: () => void }) {
  const { t } = useTranslation()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: station.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {station.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {station.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function StatusBadge({ active }: { active: boolean }) {
  const { t } = useTranslation()
  return <Badge variant={active ? 'success' : 'secondary'}>{active ? t('common.active') : t('common.inactive')}</Badge>
}

function StationFormContent({ station, nextOrder, onDone }: { station?: KitchenStation; nextOrder: number; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    name: z.string().trim().min(1, t('validation.required')).max(80, t('validation.maxLength', { count: 80 })),
    code: z.string().trim().min(1, t('validation.required')).max(20, t('validation.maxLength', { count: 20 }))
      .regex(/^[A-Za-z0-9_-]+$/, t('kitchen.codeFormat')),
    alertAfterMinutes: z.string().regex(/^\d{1,3}$/, t('kitchen.alertRange'))
      .refine((value) => Number(value) >= 1 && Number(value) <= 180, t('kitchen.alertRange')),
    sortOrder: z.string().regex(/^\d{1,2}$/, t('kitchen.sortRange')),
  })
  const form = useForm<StationForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: station?.name ?? '',
      code: station?.code ?? '',
      alertAfterMinutes: String(station?.alertAfterMinutes ?? 15),
      sortOrder: String(station?.sortOrder ?? nextOrder),
    },
  })
  const save = useMutation({
    mutationFn: (values: StationForm) => {
      const payload = {
        name: values.name.trim(),
        code: values.code.trim().toUpperCase(),
        alertAfterMinutes: Number(values.alertAfterMinutes),
        sortOrder: Number(values.sortOrder),
      }
      return station
        ? kitchenApi.updateStation(station.id, { ...payload, version: station.version })
        : kitchenApi.createStation(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: diningKeys.stations })
      toast.success(station ? t('kitchen.stationUpdated') : t('kitchen.stationCreated'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })
  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} />
          <TextField
            name="code"
            label={t('kitchen.code')}
            description={station ? t('kitchen.codeLocked') : t('kitchen.codeHint')}
            readOnly={Boolean(station)}
            autoCapitalize="characters"
          />
          <TextField name="alertAfterMinutes" label={t('kitchen.alertAfter')} description={t('kitchen.alertHint')} inputMode="numeric" />
          <TextField name="sortOrder" label={t('catalog.sortOrder')} description={t('kitchen.sortHint')} inputMode="numeric" />
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>{t('common.cancel')}</Button>
          <Button type="submit" loading={save.isPending}>
            <Save aria-hidden="true" />
            {t('common.save')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

/** Gestão das estações do KDS da loja ativa (D-122). A primeira ativa na ordem é a estação padrão. */
export function KitchenStationsPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: diningKeys.stations, queryFn: kitchenApi.listStations })
  const [editing, setEditing] = React.useState<{ station?: KitchenStation } | null>(null)
  const [toggling, setToggling] = React.useState<KitchenStation | null>(null)
  const stations = query.data ?? []
  const defaultId = stations.find((station) => station.active)?.id

  const toggle = async (station: KitchenStation) => {
    await (station.active ? kitchenApi.deactivateStation(station.id) : kitchenApi.activateStation(station.id))
    await queryClient.invalidateQueries({ queryKey: diningKeys.stations })
    toast.success(station.active ? t('kitchen.stationDeactivated') : t('kitchen.stationActivated'))
  }

  const columns: ColumnDef<KitchenStation, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-medium">{row.original.name}</span>
          {row.original.id === defaultId ? <Badge variant="outline">{t('kitchen.defaultStation')}</Badge> : null}
        </div>
      ),
    },
    { header: t('kitchen.code'), accessorKey: 'code' },
    { header: t('kitchen.alertAfter'), accessorKey: 'alertAfterMinutes', cell: ({ row }) => t('kitchen.minutes', { count: row.original.alertAfterMinutes }) },
    { header: t('catalog.sortOrder'), accessorKey: 'sortOrder' },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <StationActions station={row.original} onEdit={() => setEditing({ station: row.original })} onToggle={() => setToggling(row.original)} />
        </div>
      ),
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('kitchen.stationsTitle')}
        description={t('kitchen.stationsDescription')}
        actions={
          <>
            <Button variant="outline" asChild><Link to="/cozinha">{t('kitchen.title')}</Link></Button>
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('kitchen.newStation')}
            </Button>
          </>
        }
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={stations}
          getRowId={(station) => station.id}
          loading={query.isPending}
          emptyTitle={t('kitchen.emptyStations')}
          renderMobileCard={(station) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{station.name}</span>
                <span className="text-xs text-muted-foreground">
                  {station.code} · {t('kitchen.minutes', { count: station.alertAfterMinutes })}
                </span>
                <div className="flex gap-1">
                  <StatusBadge active={station.active} />
                  {station.id === defaultId ? <Badge variant="outline">{t('kitchen.defaultStation')}</Badge> : null}
                </div>
              </div>
              <StationActions station={station} onEdit={() => setEditing({ station })} onToggle={() => setToggling(station)} />
            </div>
          )}
        />
      )}
      <Sheet open={editing !== null} onOpenChange={(open) => !open && setEditing(null)}>
        <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
          <SheetHeader>
            <SheetTitle>{editing?.station ? t('kitchen.editStation') : t('kitchen.newStation')}</SheetTitle>
            <SheetDescription>{t('kitchen.stationFormDescription')}</SheetDescription>
          </SheetHeader>
          {editing ? (
            <StationFormContent
              key={editing.station?.id ?? 'new'}
              station={editing.station}
              nextOrder={Math.min(99, stations.reduce((max, station) => Math.max(max, station.sortOrder + 1), 0))}
              onDone={() => setEditing(null)}
            />
          ) : null}
        </SheetContent>
      </Sheet>
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('kitchen.deactivateTitle') : t('kitchen.activateTitle')}
        description={toggling?.active
          ? t('kitchen.deactivateDescription', { name: toggling.name })
          : t('kitchen.activateDescription', { name: toggling?.name ?? '' })}
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggle(toggling) : undefined)}
      />
    </div>
  )
}
