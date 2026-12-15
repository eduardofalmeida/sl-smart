import { describe, expect, it } from 'vitest'
import { AUDIT_ACTIONS } from '@/features/audit/api/audit-api'
import ptBR from './pt-BR'

const sources = import.meta.glob(['/src/**/*.{ts,tsx}', '!/src/**/*.test.{ts,tsx}'], {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>

function hasKey(path: string): boolean {
  let node: unknown = ptBR
  for (const part of path.split('.')) {
    if (typeof node !== 'object' || node === null || !(part in node)) return false
    node = (node as Record<string, unknown>)[part]
  }
  return typeof node === 'string'
}

describe('dicionário pt-BR', () => {
  it('contém todas as chaves literais usadas no código', () => {
    const missing = new Set<string>()
    const patterns = [/\bt\(\s*'([a-zA-Z0-9_.]+)'/g, /labelKey: '([a-zA-Z0-9_.]+)'/g]
    for (const [file, content] of Object.entries(sources)) {
      for (const pattern of patterns) {
        for (const [, key = ''] of content.matchAll(pattern)) {
          if (!hasKey(key)) missing.add(`${key} (${file})`)
        }
      }
    }
    expect([...missing]).toEqual([])
  })

  it('traduz todos os tipos de loja, ações de auditoria e escolhas de permissão', () => {
    for (const key of ['ADEGA', 'BAR', 'RESTAURANTE', 'LANCHONETE', 'PIZZARIA', 'OUTRO']) {
      expect(hasKey(`stores.types.${key}`)).toBe(true)
    }
    for (const key of AUDIT_ACTIONS) {
      expect(hasKey(`audit.actions.${key}`)).toBe(true)
    }
    for (const key of ['DEFAULT', 'GRANT', 'REVOKE']) {
      expect(hasKey(`users.overrideChoices.${key}`)).toBe(true)
    }
    for (const key of ['length', 'composition']) {
      expect(hasKey(`validation.password.${key}`)).toBe(true)
    }
  })
})
