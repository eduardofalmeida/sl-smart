import * as React from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router-dom'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { NativeSelect } from '@/components/ui/native-select'
import { diningKeys, kitchenApi } from '@/features/dining/api/dining-api'
import { useStationFilter } from '@/features/dining/hooks/use-station-filter'
import { enableOperationalAlerts, useOperationalAlerts } from '../hooks/use-operational-alerts'

const COLUMNS = ['NEW', 'PREPARING', 'READY'] as const

export function TvPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { stationId, setStationId, stations } = useStationFilter()
  const tickets = useQuery({
    queryKey: diningKeys.tickets(stationId),
    queryFn: () => kitchenApi.listTickets(stationId),
    refetchInterval: 5000,
  })
  const refresh = React.useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: diningKeys.tickets(stationId) })
  }, [queryClient, stationId])
  useOperationalAlerts('kitchen', refresh, t('experience.tvAlert'))

  return (
    <div className="dark flex min-h-dvh flex-col gap-4 bg-background p-6 text-foreground">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-semibold tracking-tight">{t('experience.tvTitle')}</h1>
        <div className="flex flex-wrap gap-2">
          <NativeSelect
            aria-label={t('kitchen.allStations')}
            className="w-48"
            value={stationId ?? ''}
            onChange={(event) => setStationId(event.target.value || undefined)}
          >
            <option value="">{t('kitchen.allStations')}</option>
            {stations.map((station) => (
              <option key={station.id} value={station.id}>{station.name}</option>
            ))}
          </NativeSelect>
          <Button variant="outline" onClick={() => void enableOperationalAlerts()}>{t('experience.enableAlerts')}</Button>
          <Button asChild variant="secondary"><Link to="/cozinha">{t('experience.backKitchen')}</Link></Button>
        </div>
      </div>
      {tickets.isError ? <QueryError error={tickets.error} onRetry={() => void tickets.refetch()} /> : null}
      <div className="grid min-h-0 flex-1 gap-4 md:grid-cols-3">
        {COLUMNS.map((column) => (
          <section key={column} className="flex flex-col gap-3 rounded-lg border bg-card/60 p-4">
            <h2 className="text-xl font-semibold">{t(`kitchen.stations.${column}`)}</h2>
            {(tickets.data ?? []).filter((ticket) => ticket.status === column).map((ticket) => (
              <article key={ticket.id} className="rounded-lg border bg-card p-4">
                <div className="flex items-center justify-between gap-2">
                  <strong className="text-2xl">{ticket.tableName ?? ticket.tabNumber}</strong>
                  {ticket.overdue ? <Badge variant="destructive">{t('kitchen.overdue')}</Badge> : null}
                </div>
                <ul className="mt-3 text-lg">
                  {ticket.items.map((item) => (
                    <li key={item.id}>{item.quantity} {item.displayName}</li>
                  ))}
                </ul>
              </article>
            ))}
          </section>
        ))}
      </div>
    </div>
  )
}
