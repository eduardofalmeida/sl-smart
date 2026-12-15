import { House, Wine } from 'lucide-react'
import { describe, expect, it } from 'vitest'
import type { NavItem } from './nav-items'
import { filterNavItems, normalizeSearch } from './nav-search'

const items: NavItem[] = [
  { labelKey: 'Início', to: '/', icon: House, keywords: ['painel'] },
  { labelKey: 'Produtos', to: '/produtos', icon: Wine, keywords: ['catálogo', 'bebidas'] },
]

describe('busca global', () => {
  it('normaliza acentos e caixa', () => {
    expect(normalizeSearch('  CATÁLOGO ')).toBe('catalogo')
  })

  it('filtra por rótulo e palavras-chave ignorando acentos', () => {
    const translate = (key: string) => key
    expect(filterNavItems(items, 'inicio', translate).map((i) => i.to)).toEqual(['/'])
    expect(filterNavItems(items, 'catalogo', translate).map((i) => i.to)).toEqual(['/produtos'])
    expect(filterNavItems(items, '', translate)).toHaveLength(2)
    expect(filterNavItems(items, 'inexistente', translate)).toHaveLength(0)
  })
})
