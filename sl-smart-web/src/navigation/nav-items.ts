import type { LucideIcon } from 'lucide-react'
import { Bot, Boxes, Building, Building2, ChefHat, Contact, CreditCard, Factory, FileBarChart, FileText, FolderTree, House, Landmark, Layers, LayoutDashboard, LayoutGrid, Library, MessageSquareText, Monitor, Package, PackageMinus, Palette, Percent, PieChart, Puzzle, ScrollText, Settings, ShoppingCart, Store, Tablet, Tag, Truck, Tv, Users, UtensilsCrossed, Wallet, Warehouse } from 'lucide-react'
import { env } from '@/config/env'
import type { AccessRule } from '@/features/auth/access'
import { PERMISSIONS } from '@/features/auth/types'

export type NavGroupId = 'operation' | 'catalog' | 'stock' | 'management' | 'settings' | 'platform'

export const NAV_GROUPS: Record<NavGroupId, { labelKey: string; icon: LucideIcon }> = {
  operation: { labelKey: 'nav.groups.operation', icon: UtensilsCrossed },
  catalog: { labelKey: 'nav.groups.catalog', icon: Library },
  stock: { labelKey: 'nav.groups.stock', icon: Warehouse },
  management: { labelKey: 'nav.groups.management', icon: PieChart },
  settings: { labelKey: 'nav.groups.settings', icon: Settings },
  platform: { labelKey: 'nav.groups.platform', icon: Layers },
}

const NAV_GROUP_ORDER: NavGroupId[] = ['operation', 'catalog', 'stock', 'management', 'settings', 'platform']

export interface NavItem {
  /** Chave de tradução do rótulo. */
  labelKey: string
  to: string
  icon: LucideIcon
  /** Termos extras para a busca global (Ctrl/Cmd + K). */
  keywords?: string[]
  /** Exibido na barra inferior do mobile. */
  primaryMobile?: boolean
  /** Disponível somente no ambiente de desenvolvimento. */
  devOnly?: boolean
  /** Quem pode ver o item; a rota correspondente aplica a mesma regra. */
  access?: AccessRule
  /** Grupo da lateral. Itens sem grupo ficam só na busca. */
  group?: NavGroupId
  /** Quando falso, o destino continua na busca e na rota, fora da lateral. */
  sidebar?: boolean
}

/**
 * Fonte única de navegação para sidebar, menu mobile, busca global e regras de acesso das rotas.
 * Um item só entra aqui quando a tela correspondente estiver implementada de ponta a ponta.
 */
const NAV_ITEMS: NavItem[] = [
  { labelKey: 'nav.home', to: '/', icon: House, keywords: ['inicio', 'painel', 'home'], primaryMobile: true, group: 'operation' },
  {
    labelKey: 'nav.dashboard',
    to: '/dashboard',
    icon: LayoutDashboard,
    keywords: ['indicadores', 'vendas', 'gerencial'],
    access: { permission: PERMISSIONS.reportsView },
    group: 'management',
  },
  {
    labelKey: 'nav.reports',
    to: '/relatorios',
    icon: FileBarChart,
    keywords: ['exportar', 'csv', 'pdf', 'xlsx'],
    access: { permission: PERMISSIONS.reportsView },
    group: 'management',
  },
  {
    labelKey: 'nav.pos',
    to: '/pdv',
    icon: Monitor,
    keywords: ['venda', 'caixa', 'balcao', 'pos'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.pdvAccess },
    group: 'operation',
  },
  {
    labelKey: 'nav.cash',
    to: '/caixa',
    icon: Wallet,
    keywords: ['turno', 'sangria', 'suprimento', 'fechamento'],
    access: { permission: PERMISSIONS.cashierOpen },
    group: 'operation',
  },
  {
    labelKey: 'nav.tabs',
    to: '/comandas',
    icon: LayoutGrid,
    keywords: ['mesas', 'salao', 'garcom', 'comanda'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.tabManage },
    group: 'operation',
  },
  {
    labelKey: 'nav.kitchen',
    to: '/cozinha',
    icon: ChefHat,
    keywords: ['kds', 'producao', 'pedidos', 'pratos'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.kitchenView },
    group: 'operation',
  },
  {
    labelKey: 'nav.kitchenStations',
    to: '/cozinha/estacoes',
    icon: ChefHat,
    keywords: ['kds', 'bar', 'estacao', 'praca', 'setor', 'cozinha'],
    access: { permission: PERMISSIONS.settingsManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.tv',
    to: '/tv',
    icon: Tv,
    keywords: ['painel', 'kds', 'fullscreen'],
    access: { permission: PERMISSIONS.kitchenView },
    sidebar: false,
  },
  {
    labelKey: 'nav.kiosk',
    to: '/quiosque',
    icon: Tablet,
    keywords: ['autoatendimento', 'totem'],
    access: { permission: PERMISSIONS.pdvAccess },
    sidebar: false,
  },
  {
    labelKey: 'nav.assistant',
    to: '/assistente',
    icon: Bot,
    keywords: ['consulta', 'dre', 'estoque'],
    access: { permission: PERMISSIONS.reportsView },
    group: 'management',
  },
  {
    labelKey: 'nav.delivery',
    to: '/delivery',
    icon: Truck,
    keywords: ['entrega', 'kanban', 'whatsapp', 'pedido'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.deliveryManage },
    group: 'operation',
  },
  {
    labelKey: 'nav.platformHome',
    to: '/plataforma',
    icon: LayoutDashboard,
    keywords: ['painel', 'mrr', 'indicadores', 'assinaturas'],
    primaryMobile: true,
    access: { platformAdmin: true },
    group: 'platform',
  },
  {
    labelKey: 'nav.platformTenants',
    to: '/plataforma/empresas',
    icon: Building2,
    keywords: ['clientes', 'cadastro', 'onboarding', 'tenants'],
    primaryMobile: true,
    access: { platformAdmin: true },
    group: 'platform',
  },
  {
    labelKey: 'nav.platformPlans',
    to: '/plataforma/planos',
    icon: CreditCard,
    keywords: ['assinaturas', 'mrr', 'planos', 'cobranca'],
    access: { platformAdmin: true },
    group: 'platform',
  },
  {
    labelKey: 'nav.platformAudit',
    to: '/plataforma/auditoria',
    icon: ScrollText,
    keywords: ['historico', 'logs', 'plataforma'],
    access: { platformAdmin: true },
    group: 'platform',
  },
  {
    labelKey: 'nav.platformAdmins',
    to: '/plataforma/administradores',
    icon: Users,
    keywords: ['administradores', 'acesso', 'plataforma'],
    access: { platformAdmin: true },
    group: 'platform',
  },
  {
    labelKey: 'nav.company',
    to: '/empresa',
    icon: Building,
    keywords: ['cnpj', 'razao social', 'configuracoes', 'dados'],
    access: { permission: PERMISSIONS.settingsManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.stores',
    to: '/lojas',
    icon: Store,
    keywords: ['filiais', 'unidades', 'estabelecimentos'],
    access: { permission: PERMISSIONS.storesManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.users',
    to: '/usuarios',
    icon: Users,
    keywords: ['funcionarios', 'equipe', 'permissoes', 'papeis', 'acesso'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.usersManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.kioskDevices',
    to: '/totens',
    icon: Tablet,
    keywords: ['totem', 'autoatendimento', 'quiosque', 'link', 'tablet'],
    access: { permission: PERMISSIONS.settingsManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.dailySummary',
    to: '/resumo-do-dia',
    icon: MessageSquareText,
    keywords: ['whatsapp', 'fechamento', 'resumo', 'relatorio', 'dono'],
    access: { permission: PERMISSIONS.settingsManage },
    group: 'settings',
  },
  {
    labelKey: 'nav.audit',
    to: '/auditoria',
    icon: ScrollText,
    keywords: ['historico', 'logs', 'seguranca', 'registro'],
    access: { permission: PERMISSIONS.auditView },
    group: 'settings',
  },
  {
    labelKey: 'nav.products',
    to: '/catalogo/produtos',
    icon: Package,
    keywords: ['catalogo', 'itens', 'bebidas', 'cardapio'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.catalogView },
    group: 'catalog',
  },
  {
    labelKey: 'nav.categories',
    to: '/catalogo/categorias',
    icon: FolderTree,
    keywords: ['grupos', 'subcategorias'],
    access: { permission: PERMISSIONS.catalogView },
    group: 'catalog',
  },
  {
    labelKey: 'nav.addons',
    to: '/catalogo/adicionais',
    icon: Puzzle,
    keywords: ['complementos', 'opcoes', 'extras'],
    access: { permission: PERMISSIONS.catalogView },
    group: 'catalog',
  },
  {
    labelKey: 'nav.prices',
    to: '/catalogo/precos',
    icon: Tag,
    keywords: ['tabela', 'disponibilidade', 'loja'],
    access: { permission: PERMISSIONS.pricesManage },
    group: 'catalog',
  },
  {
    labelKey: 'nav.promotions',
    to: '/catalogo/promocoes',
    icon: Percent,
    keywords: ['happy hour', 'desconto', 'oferta'],
    access: { permission: PERMISSIONS.pricesManage },
    group: 'catalog',
  },
  {
    labelKey: 'nav.stock',
    to: '/estoque',
    icon: Boxes,
    keywords: ['saldos', 'movimentacoes', 'transferencias', 'inventario', 'lotes'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.inventoryView },
    group: 'stock',
  },
  {
    labelKey: 'nav.suppliers',
    to: '/estoque/fornecedores',
    icon: Factory,
    keywords: ['compras', 'cnpj'],
    access: { permission: PERMISSIONS.inventoryView },
    group: 'stock',
  },
  {
    labelKey: 'nav.purchases',
    to: '/estoque/compras',
    icon: ShoppingCart,
    keywords: ['pedidos', 'recebimento', 'compra'],
    access: { permission: PERMISSIONS.inventoryView },
    group: 'stock',
  },
  {
    labelKey: 'nav.replenishment',
    to: '/estoque/reposicao',
    icon: PackageMinus,
    keywords: ['minimo', 'sugestao', 'compra'],
    access: { permission: PERMISSIONS.inventoryView },
    group: 'stock',
  },
  {
    labelKey: 'nav.customers',
    to: '/clientes',
    icon: Contact,
    keywords: ['fidelidade', 'fiado', 'cashback', 'cadastro'],
    primaryMobile: true,
    access: { permission: PERMISSIONS.customersManage },
    group: 'management',
  },
  {
    labelKey: 'nav.finance',
    to: '/financeiro',
    icon: Landmark,
    keywords: ['contas', 'dre', 'fluxo', 'comissao', 'pagar', 'receber'],
    access: { permission: PERMISSIONS.financeView },
    group: 'management',
  },
  {
    labelKey: 'nav.fiscal',
    to: '/fiscal',
    icon: FileText,
    keywords: ['nfce', 'sat', 'nfe', 'xml', 'nota'],
    access: { permission: PERMISSIONS.financeView },
    group: 'management',
  },
  { labelKey: 'nav.designSystem', to: '/design-system', icon: Palette, keywords: ['componentes', 'ui'], devOnly: true, sidebar: false },
]

/** Casa a rota atual com o destino. A raiz só vale na entrada. */
export function navItemMatches(pathname: string, item: NavItem): boolean {
  if (item.to === '/') return pathname === '/'
  return pathname === item.to || pathname.startsWith(`${item.to}/`)
}

/**
 * Marca só o destino exato quando ele é prefixo de outro item visível.
 * `/estoque` deixa de acender em fornecedores; `/delivery` continua ativo em `/delivery/config`.
 */
export function navLinkIsExact(item: NavItem, items: NavItem[]): boolean {
  if (item.to === '/') return true
  return items.some((other) => other !== item && other.sidebar !== false && other.to.startsWith(`${item.to}/`))
}

/** Destino mais específico que cobre o caminho. */
export function bestNavMatch(pathname: string, items: NavItem[]): NavItem | null {
  return (
    items
      .filter((item) => navItemMatches(pathname, item))
      .sort((left, right) => right.to.length - left.to.length)[0] ?? null
  )
}

/** Trilha das telas de gestão. Operação, TV e quiosque ficam sem trilha. */
export function adminBreadcrumb(pathname: string, items: NavItem[]): { group: NavGroupId; labelKey: string } | null {
  const match = bestNavMatch(pathname, items)
  if (!match?.group || match.group === 'operation' || match.sidebar === false) return null
  return { group: match.group, labelKey: match.labelKey }
}

const MOBILE_PRIORITY = ['/', '/pdv', '/delivery', '/comandas', '/cozinha']

/**
 * Até quatro atalhos. Delivery entra antes de Cozinha e de Comandas,
 * e não sai da barra para abrir espaço para a cozinha.
 */
export function mobilePrimaryItems(items: NavItem[], limit = 4): NavItem[] {
  const available = items.filter((item) => item.primaryMobile)
  const preferred = MOBILE_PRIORITY.flatMap((path) => {
    const found = available.find((item) => item.to === path)
    return found ? [found] : []
  })
  const rest = available.filter((item) => !MOBILE_PRIORITY.includes(item.to))
  return [...preferred, ...rest].slice(0, limit)
}

/** O administrador da plataforma não usa o início da operação. */
export function applyPlatformEntry(items: NavItem[], isPlatformAdmin: boolean): NavItem[] {
  if (!isPlatformAdmin) return items
  return items.filter((item) => item.to !== '/')
}

/** Quem vê relatórios entra pelo Painel em `/` e não ganha um segundo item em Gestão. */
export function applyDashboardEntry(items: NavItem[], canViewReports: boolean): NavItem[] {
  if (!canViewReports) return items
  return items.flatMap((item) => {
    if (item.to === '/dashboard') return []
    if (item.to === '/') return [{ ...item, labelKey: 'nav.dashboard' }]
    return [item]
  })
}

export function groupNavItems(items: NavItem[]): Array<{ id: NavGroupId; items: NavItem[] }> {
  const visible = items.filter((item) => item.sidebar !== false && item.group)
  return NAV_GROUP_ORDER.map((id) => ({ id, items: visible.filter((item) => item.group === id) })).filter((group) => group.items.length > 0)
}

export function getNavItems(options: { includeDev?: boolean; isAllowed?: (rule: AccessRule | undefined) => boolean } = {}): NavItem[] {
  const includeDev = options.includeDev ?? env.isDev
  const isAllowed = options.isAllowed ?? ((rule) => !rule)
  return NAV_ITEMS.filter((item) => (includeDev || !item.devOnly) && isAllowed(item.access))
}

/** Regra de acesso da rota, para que tela e menu nunca divirjam. */
export function accessRuleFor(path: string): AccessRule {
  const item = NAV_ITEMS.find((candidate) => candidate.to === path)
  if (!item?.access) throw new Error(`Rota sem regra de acesso em nav-items: ${path}`)
  return item.access
}
