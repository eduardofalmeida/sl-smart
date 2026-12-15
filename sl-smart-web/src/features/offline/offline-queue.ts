import type { OfflineSaleRequest, OfflineSnapshot } from './api/offline-api'
import { offlineApi } from './api/offline-api'

export type QueueStatus = 'pending' | 'failed'

export interface QueuedSale {
  id: string
  idempotencyKey: string
  request: OfflineSaleRequest
  createdAt: string
  status: QueueStatus
  error?: string
}

const memory: { snapshot: OfflineSnapshot | null; sales: QueuedSale[] } = { snapshot: null, sales: [] }

function hasIndexedDb(): boolean {
  return typeof indexedDB !== 'undefined'
}

async function db() {
  const { default: Dexie } = await import('dexie')
  const instance = new Dexie('sl-smart-offline')
  instance.version(1).stores({
    snapshot: 'id',
    sales: 'id,status,createdAt',
  })
  return instance
}

export async function cacheSnapshot(snapshot: OfflineSnapshot): Promise<void> {
  memory.snapshot = snapshot
  if (!hasIndexedDb()) return
  const store = await db()
  await store.table('snapshot').put({ id: 'current', ...snapshot })
}

export async function loadCachedSnapshot(): Promise<OfflineSnapshot | null> {
  if (memory.snapshot) return memory.snapshot
  if (!hasIndexedDb()) return null
  const store = await db()
  const row = await store.table('snapshot').get('current')
  if (!row) return null
  const { id: _id, ...snapshot } = row as OfflineSnapshot & { id: string }
  memory.snapshot = snapshot
  return snapshot
}

export async function enqueueSale(request: OfflineSaleRequest, idempotencyKey: string): Promise<QueuedSale> {
  const item: QueuedSale = {
    id: crypto.randomUUID(),
    idempotencyKey,
    request,
    createdAt: new Date().toISOString(),
    status: 'pending',
  }
  memory.sales.push(item)
  if (hasIndexedDb()) {
    const store = await db()
    await store.table('sales').put(item)
  }
  return item
}

export async function listQueuedSales(): Promise<QueuedSale[]> {
  if (hasIndexedDb()) {
    const store = await db()
    const rows = await store.table('sales').toArray()
    memory.sales = rows as QueuedSale[]
  }
  return [...memory.sales].sort((a, b) => a.createdAt.localeCompare(b.createdAt))
}

export async function syncQueuedSales(): Promise<{ synced: number; failed: number }> {
  const pending = (await listQueuedSales()).filter((item) => item.status === 'pending' || item.status === 'failed')
  let synced = 0
  let failed = 0
  for (const item of pending) {
    try {
      await offlineApi.syncSale(item.request, item.idempotencyKey)
      memory.sales = memory.sales.filter((row) => row.id !== item.id)
      if (hasIndexedDb()) {
        const store = await db()
        await store.table('sales').delete(item.id)
      }
      synced += 1
    } catch (error) {
      item.status = 'failed'
      item.error = error instanceof Error ? error.message : 'Falha ao sincronizar'
      failed += 1
      if (hasIndexedDb()) {
        const store = await db()
        await store.table('sales').put(item)
      }
    }
  }
  return { synced, failed }
}

export function resetOfflineQueueForTests(): void {
  memory.snapshot = null
  memory.sales = []
}
