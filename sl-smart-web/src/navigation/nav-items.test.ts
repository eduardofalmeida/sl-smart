import { describe, expect, it } from 'vitest'
import {
  adminBreadcrumb,
  applyDashboardEntry,
  applyPlatformEntry,
  getNavItems,
  mobilePrimaryItems,
  navLinkIsExact,
} from './nav-items'

const items = getNavItems({ includeDev: false, isAllowed: () => true })

describe('navegação', () => {
  it('marca Saldos só na própria rota e mantém Delivery ativo na configuração', () => {
    const stock = items.find((item) => item.to === '/estoque')
    const delivery = items.find((item) => item.to === '/delivery')
    const tabs = items.find((item) => item.to === '/comandas')
    expect(stock && navLinkIsExact(stock, items)).toBe(true)
    expect(delivery && navLinkIsExact(delivery, items)).toBe(false)
    expect(tabs && navLinkIsExact(tabs, items)).toBe(false)
  })

  it('monta trilha só nas telas de gestão', () => {
    expect(adminBreadcrumb('/estoque/fornecedores', items)).toEqual({ group: 'stock', labelKey: 'nav.suppliers' })
    expect(adminBreadcrumb('/catalogo/produtos', items)).toEqual({ group: 'catalog', labelKey: 'nav.products' })
    expect(adminBreadcrumb('/pdv', items)).toBeNull()
    expect(adminBreadcrumb('/caixa', items)).toBeNull()
    expect(adminBreadcrumb('/', items)).toBeNull()
  })

  it('mantém Delivery na barra inferior e só inclui Cozinha quando cabe', () => {
    expect(mobilePrimaryItems(items).map((item) => item.to)).toEqual(['/', '/pdv', '/delivery', '/comandas'])
    const withoutTabs = items.filter((item) => item.to !== '/comandas')
    expect(mobilePrimaryItems(withoutTabs).map((item) => item.to)).toEqual(['/', '/pdv', '/delivery', '/cozinha'])
  })

  it('tira o início do administrador da plataforma e mantém o painel da área', () => {
    const platform = applyPlatformEntry(items, true)
    expect(platform.some((item) => item.to === '/')).toBe(false)
    expect(platform.some((item) => item.to === '/plataforma')).toBe(true)
    expect(applyPlatformEntry(items, false).some((item) => item.to === '/')).toBe(true)
    const home = platform.find((item) => item.to === '/plataforma')
    expect(home && navLinkIsExact(home, platform)).toBe(true)
  })

  it('chama a entrada de Painel para quem vê relatórios, inclusive o admin da plataforma', () => {
    const labeled = applyDashboardEntry(items, true)
    expect(labeled.find((item) => item.to === '/')?.labelKey).toBe('nav.dashboard')
    expect(labeled.some((item) => item.to === '/dashboard')).toBe(false)
    expect(applyDashboardEntry(items, false).some((item) => item.to === '/dashboard')).toBe(true)
  })
})
