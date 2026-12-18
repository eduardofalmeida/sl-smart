import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { useSessionStore } from '@/stores/session-store'
import { diningKeys, kitchenApi } from '../api/dining-api'

const PREFIX = 'slsmart.kds.station'

function storageKey(storeId: string | null | undefined) {
  return `${PREFIX}.${storeId ?? 'default'}`
}

function readStored(storeId: string | null | undefined): string | undefined {
  try {
    return localStorage.getItem(storageKey(storeId)) ?? undefined
  } catch {
    return undefined
  }
}

/**
 * Filtro de estação do KDS lembrado por aparelho e por loja (D-122). Uma estação salva que foi
 * desativada ou removida volta para "Todas".
 */
export function useStationFilter() {
  const storeId = useSessionStore((state) => state.activeStoreId)
  const stations = useQuery({ queryKey: diningKeys.stations, queryFn: kitchenApi.listStations })
  const [selected, setSelected] = React.useState<string | undefined>(() => readStored(storeId))
  const active = React.useMemo(() => (stations.data ?? []).filter((station) => station.active), [stations.data])
  const stationId = selected && (!stations.data || active.some((station) => station.id === selected)) ? selected : undefined

  const choose = React.useCallback((next: string | undefined) => {
    setSelected(next)
    try {
      if (next) localStorage.setItem(storageKey(storeId), next)
      else localStorage.removeItem(storageKey(storeId))
    } catch {
      // Navegador sem armazenamento local: o filtro vale só nesta tela.
    }
  }, [storeId])

  return { stationId, setStationId: choose, stations: active, stationsQuery: stations }
}
