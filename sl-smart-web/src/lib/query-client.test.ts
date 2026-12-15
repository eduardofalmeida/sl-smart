import { describe, expect, it } from 'vitest'
import { ApiError } from './api/api-error'
import { createQueryClient } from './query-client'

describe('createQueryClient', () => {
  const retry = createQueryClient().getDefaultOptions().queries?.retry as (count: number, error: unknown) => boolean

  it('não repete erros 4xx', () => {
    expect(retry(0, new ApiError({ message: 'x', status: 404, code: 'RESOURCE_NOT_FOUND' }))).toBe(false)
  })

  it('repete falhas de rede e 5xx até duas vezes', () => {
    const networkError = new ApiError({ message: 'x', status: 0, code: 'NETWORK_ERROR' })
    expect(retry(0, networkError)).toBe(true)
    expect(retry(1, new ApiError({ message: 'x', status: 503, code: 'SERVICE_UNAVAILABLE' }))).toBe(true)
    expect(retry(2, networkError)).toBe(false)
  })
})
