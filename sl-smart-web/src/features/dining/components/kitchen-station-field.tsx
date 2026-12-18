import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { SelectField } from '@/components/ui/form-fields'
import { diningKeys, kitchenApi } from '../api/dining-api'
import { NO_STATION } from './kitchen-station-value'


/**
 * Escolhe a estação do KDS pelo código (D-122). As estações são da loja ativa; um código salvo que
 * não exista nela continua visível para não ser apagado sem querer.
 */
export function KitchenStationField({
  name,
  label,
  inheritLabel,
  current,
}: {
  name: string
  label: string
  inheritLabel: string
  current?: string | null
}) {
  const { t } = useTranslation()
  const stations = useQuery({ queryKey: diningKeys.stations, queryFn: kitchenApi.listStations, staleTime: 60_000 })
  const options = [
    { value: NO_STATION, label: inheritLabel },
    ...(stations.data ?? []).map((station) => ({
      value: station.code,
      label: station.active ? station.name : `${station.name} (${t('common.inactive')})`,
    })),
  ]
  if (current && !options.some((option) => option.value === current)) {
    options.push({ value: current, label: t('kitchen.unknownStation', { code: current }) })
  }
  return (
    <SelectField
      name={name}
      label={label}
      options={options}
      description={stations.isError ? t('kitchen.stationsUnavailable') : t('kitchen.stationFieldHint')}
    />
  )
}
