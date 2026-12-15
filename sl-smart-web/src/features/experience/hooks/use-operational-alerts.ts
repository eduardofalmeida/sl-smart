import * as React from 'react'
import { useStoreRealtime } from '@/features/dining/hooks/use-store-realtime'

export function useOperationalAlerts(
  channel: 'kitchen' | 'floor' | 'delivery',
  onEvent: () => void,
  message: string,
) {
  const notify = React.useCallback(() => {
    onEvent()
    if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return
    new Notification('SL Smart', { body: message })
  }, [onEvent, message])

  useStoreRealtime(channel, notify)
}

export async function enableOperationalAlerts(): Promise<NotificationPermission | 'unsupported'> {
  if (typeof Notification === 'undefined') return 'unsupported'
  if (Notification.permission !== 'default') return Notification.permission
  return Notification.requestPermission()
}
