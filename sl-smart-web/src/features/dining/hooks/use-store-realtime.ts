import { Client } from '@stomp/stompjs'
import * as React from 'react'
import { useSessionStore } from '@/stores/session-store'

function brokerUrl(): string {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/stomp`
}

export function useStoreRealtime(channel: 'kitchen' | 'floor' | 'delivery', onEvent: () => void) {
  const token = useSessionStore((state) => state.accessToken)
  const storeId = useSessionStore((state) => state.activeStoreId)
  const callback = React.useRef(onEvent)
  React.useEffect(() => {
    callback.current = onEvent
  }, [onEvent])

  React.useEffect(() => {
    if (!token || !storeId) return undefined
    const client = new Client({
      brokerURL: brokerUrl(),
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      onConnect: () => {
        client.subscribe(`/topic/store.${storeId}.${channel}`, () => callback.current())
      },
    })
    client.activate()
    return () => {
      void client.deactivate()
    }
  }, [token, storeId, channel])
}
