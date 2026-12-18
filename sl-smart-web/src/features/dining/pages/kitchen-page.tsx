import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { KanbanColumn } from '@/components/layout/kanban-column'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { NativeSelect } from '@/components/ui/native-select'
import { Skeleton } from '@/components/ui/skeleton'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { enableOperationalAlerts, useOperationalAlerts } from '@/features/experience/hooks/use-operational-alerts'
import { useMediaQuery } from '@/lib/use-media-query'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { diningKeys, kitchenApi, type KitchenTicket } from '../api/dining-api'
import { useStationFilter } from '../hooks/use-station-filter'

const COLUMNS = ['NEW', 'PREPARING', 'READY'] as const
const NEXT = { NEW: 'PREPARING', PREPARING: 'READY', READY: 'DELIVERED' } as const
const ACTION = { NEW: 'kitchen.start', PREPARING: 'kitchen.ready', READY: 'kitchen.deliver' } as const

export function KitchenPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { stationId, setStationId, stations } = useStationFilter()
  const { can } = useAuthorization()
  const [status, setStatus] = React.useState<(typeof COLUMNS)[number]>('NEW')
  const board = useMediaQuery('(min-width: 1024px)')
  const tickets = useQuery({
    queryKey: diningKeys.tickets(stationId),
    queryFn: () => kitchenApi.listTickets(stationId),
    refetchInterval: 5000,
  })
  const refresh = React.useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: diningKeys.tickets(stationId) })
  }, [queryClient, stationId])
  useOperationalAlerts('kitchen', refresh, t('experience.tvAlert'))

  const advance = useMutation({
    mutationFn: ({ id, status }: { id: string; status: KitchenTicket['status'] }) => kitchenApi.advance(id, status),
    onSuccess: refresh,
    onError: (error) => toastApiError(error),
  })

  return (
    <div className="flex min-h-0 flex-1 flex-col gap-4">
      <PageHeader
        title={t('kitchen.title')}
        actions={
          <>
            <NativeSelect
              aria-label={t('kitchen.allStations')}
              className="w-44"
              value={stationId ?? ''}
              onChange={(event) => setStationId(event.target.value || undefined)}
            >
              <option value="">{t('kitchen.allStations')}</option>
              {stations.map((station) => (
                <option key={station.id} value={station.id}>{station.name}</option>
              ))}
            </NativeSelect>
            <Button variant="outline" size="sm" asChild>
              <Link to="/tv">{t('nav.tv')}</Link>
            </Button>
            {can(PERMISSIONS.settingsManage) ? (
              <Button variant="outline" size="sm" asChild>
                <Link to="/cozinha/estacoes">{t('kitchen.manageStations')}</Link>
              </Button>
            ) : null}
            <Button variant="outline" size="sm" onClick={() => void enableOperationalAlerts()}>
              {t('experience.enableAlerts')}
            </Button>
          </>
        }
      />
      {tickets.isError ? <QueryError error={tickets.error} onRetry={() => void tickets.refetch()} /> : null}
      {tickets.isPending ? (
        <div className={board ? 'grid gap-3 lg:grid-cols-3' : 'grid gap-3'} aria-busy="true" aria-label={t('common.loading')}>
          <Skeleton className="h-40" />
          {board ? <Skeleton className="h-40" /> : null}
          {board ? <Skeleton className="h-40" /> : null}
        </div>
      ) : null}
      {!tickets.isPending && !board ? (
        <>
          <SegmentedControl
            scroll
            size="touch"
            label={t('kitchen.title')}
            value={status}
            onValueChange={setStatus}
            options={COLUMNS.map((column) => ({
              value: column,
              label: t(`kitchen.stations.${column}`),
              count: (tickets.data ?? []).filter((ticket) => ticket.status === column).length,
            }))}
          />
          <div className="grid gap-2">
            <TicketList
              tickets={(tickets.data ?? []).filter((ticket) => ticket.status === status)}
              empty={t('kitchen.empty')}
              actionLabel={t(ACTION[status])}
              pending={advance.isPending}
              onAdvance={(id) => advance.mutate({ id, status: NEXT[status] })}
            />
          </div>
        </>
      ) : null}
      {!tickets.isPending && board ? (
        <div className="grid min-h-0 flex-1 gap-3 lg:grid-cols-3">
          {COLUMNS.map((column) => {
            const columnTickets = (tickets.data ?? []).filter((ticket) => ticket.status === column)
            return (
              <KanbanColumn key={column} className="min-w-0" title={t(`kitchen.stations.${column}`)} count={columnTickets.length} empty={t('kitchen.empty')}>
                {columnTickets.map((ticket) => (
                  <TicketCard
                    key={ticket.id}
                    ticket={ticket}
                    actionLabel={t(ACTION[column])}
                    pending={advance.isPending}
                    onAdvance={() => advance.mutate({ id: ticket.id, status: NEXT[column] })}
                  />
                ))}
              </KanbanColumn>
            )
          })}
        </div>
      ) : null}
    </div>
  )
}

function TicketList({
  tickets,
  empty,
  actionLabel,
  pending,
  onAdvance,
}: {
  tickets: KitchenTicket[]
  empty: string
  actionLabel: string
  pending: boolean
  onAdvance: (id: string) => void
}) {
  if (tickets.length === 0) return <p className="py-8 text-center text-sm text-muted-foreground">{empty}</p>
  return tickets.map((ticket) => (
    <TicketCard
      key={ticket.id}
      ticket={ticket}
      actionLabel={actionLabel}
      pending={pending}
      onAdvance={() => onAdvance(ticket.id)}
    />
  ))
}

function TicketCard({
  ticket,
  actionLabel,
  pending,
  onAdvance,
}: {
  ticket: KitchenTicket
  actionLabel: string
  pending: boolean
  onAdvance: () => void
}) {
  const { t } = useTranslation()
  return (
    <article className="rounded-lg border bg-card p-3">
      <div className="flex items-center justify-between gap-2">
        <strong>{ticket.tableName ?? ticket.tabNumber}</strong>
        {ticket.overdue ? <Badge variant="destructive">{t('kitchen.overdue')}</Badge> : null}
        {ticket.alerted ? <Badge variant="warning">{t('kitchen.alerted')}</Badge> : null}
      </div>
      <ul className="mt-2 text-sm">
        {ticket.items.map((item) => (
          <li key={item.id}>
            {item.quantity} {item.displayName}
            {item.notes ? ` — ${item.notes}` : ''}
          </li>
        ))}
      </ul>
      <Button className="mt-3 w-full" size="lg" disabled={pending} onClick={onAdvance}>
        {actionLabel}
      </Button>
    </article>
  )
}
