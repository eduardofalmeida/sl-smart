import { useQuery } from '@tanstack/react-query'
import { fetchSystemStatus } from '../api/system-api'

export const systemStatusQueryKey = ['system', 'status'] as const

const POLL_INTERVAL_MS = 60_000

export function useSystemStatus() {
  return useQuery({
    queryKey: systemStatusQueryKey,
    queryFn: fetchSystemStatus,
    refetchInterval: POLL_INTERVAL_MS,
    staleTime: POLL_INTERVAL_MS / 2,
  })
}
