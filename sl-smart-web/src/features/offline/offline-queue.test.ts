import { afterEach, describe, expect, it, vi } from 'vitest'
import { offlineApi } from './api/offline-api'
import { enqueueSale, listQueuedSales, resetOfflineQueueForTests, syncQueuedSales } from './offline-queue'

vi.mock('./api/offline-api', () => ({
  offlineApi: {
    syncSale: vi.fn(),
  },
}))

describe('fila offline', () => {
  afterEach(() => {
    resetOfflineQueueForTests()
    vi.clearAllMocks()
  })

  it('não trata pendente como registrada e remove só após o servidor aceitar', async () => {
    const queued = await enqueueSale({
      items: [{ variantId: 'v-1', quantity: '1' }],
      payments: [{ paymentMethodId: 'cash', amount: '8.90' }],
    }, 'key-1')
    expect(queued.status).toBe('pending')
    expect(await listQueuedSales()).toHaveLength(1)

    vi.mocked(offlineApi.syncSale).mockRejectedValueOnce(new Error('offline'))
    await expect(syncQueuedSales()).resolves.toEqual({ synced: 0, failed: 1 })
    expect((await listQueuedSales())[0]?.status).toBe('failed')

    vi.mocked(offlineApi.syncSale).mockResolvedValueOnce({ id: 'sale-1' } as never)
    await expect(syncQueuedSales()).resolves.toEqual({ synced: 1, failed: 0 })
    expect(await listQueuedSales()).toHaveLength(0)
  })
})
