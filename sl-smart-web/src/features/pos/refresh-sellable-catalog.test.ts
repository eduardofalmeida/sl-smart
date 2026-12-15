import { QueryClient } from '@tanstack/react-query'
import { describe, expect, it } from 'vitest'
import { offlineKeys } from '@/features/offline/api/offline-api'
import { refreshSellableCatalog } from './api/pos-api'

describe('catálogo de venda', () => {
  it('descarta o cache do PDV, do snapshot e da comanda', async () => {
    const client = new QueryClient()
    client.setQueryData(['pos', 'items', '', undefined, 'pages'], { pages: [{ content: [{ displayName: 'teste' }] }] })
    client.setQueryData(['pos', 'item', 'v-1'], { item: { displayName: 'teste' } })
    client.setQueryData(offlineKeys.snapshot, { items: [{ displayName: 'teste' }] })
    client.setQueryData(['dining', 'catalog', ''], { content: [{ displayName: 'teste' }] })

    await refreshSellableCatalog(client)

    expect(client.getQueryData(['pos', 'items', '', undefined, 'pages'])).toBeUndefined()
    expect(client.getQueryData(['pos', 'item', 'v-1'])).toBeUndefined()
    expect(client.getQueryData(offlineKeys.snapshot)).toBeUndefined()
    expect(client.getQueryData(['dining', 'catalog', ''])).toBeUndefined()
  })
})
