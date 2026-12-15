import { describe, expect, it } from 'vitest'
import { safeInternalPath } from './safe-redirect'

describe('safeInternalPath', () => {
  it.each(['/', '/pdv', '/comandas/123?aba=itens', '/relatorios#vendas'])('aceita caminho interno %s', (path) => {
    expect(safeInternalPath(path)).toBe(path)
  })

  it.each([
    null,
    undefined,
    '',
    'https://malicioso.example',
    '//malicioso.example',
    '/\\malicioso.example',
    '\\\\malicioso.example',
    '/%5Cmalicioso.example',
    '%2F%2Fmalicioso.example',
    'javascript:alert(1)',
    '/javascript:alert(1)',
    'pdv',
    '/pdv\nSet-Cookie:x',
    '%E0%A4%A',
  ])('rejeita destino inseguro %s', (path) => {
    expect(safeInternalPath(path, '/inicio')).toBe('/inicio')
  })
})
