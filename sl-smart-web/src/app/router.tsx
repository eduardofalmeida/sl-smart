import type * as React from 'react'
import { Outlet, createBrowserRouter, type RouteObject } from 'react-router-dom'
import { AppLayout } from '@/components/layout/app-layout'
import { env } from '@/config/env'
import { RequireAccess } from '@/features/auth/components/require-access'
import { RequireAuth } from '@/features/auth/components/require-auth'
import { CHANGE_PASSWORD_PATH, LOGIN_PATH } from '@/features/auth/paths'
import { ChangePasswordPage } from '@/features/auth/pages/change-password-page'
import { LoginPage } from '@/features/auth/pages/login-page'
import { LandingPage } from '@/features/home/pages/home-page'
import { accessRuleFor } from '@/navigation/nav-items'
import { NotFoundPage } from '@/pages/not-found-page'
import { RouteErrorPage } from '@/pages/route-error-page'
import {
  AddonsRoute,
  AuditRoute,
  CategoriesRoute,
  CompanyRoute,
  DesignSystemRoute,
  PlatformAdminsRoute,
  PlatformAuditRoute,
  PlatformDashboardRoute,
  PlatformPlansRoute,
  PlatformTenantDetailRoute,
  PlatformTenantsRoute,
  DashboardRoute,
  ReportsRoute,
  PricesRoute,
  ProductsRoute,
  PromotionsRoute,
  CashRoute,
  CustomersRoute,
  DeliveryConfigRoute,
  DeliveryRoute,
  FinanceRoute,
  FiscalRoute,
  FloorRoute,
  KitchenRoute,
  KitchenStationsRoute,
  DailySummaryRoute,
  PdvRoute,
  StorefrontRoute,
  TabRoute,
  TrackingRoute,
  PurchasesRoute,
  StockRoute,
  StoresRoute,
  SuppliersRoute,
  UsersRoute,
  AssistantRoute,
  ReplenishmentRoute,
  TvRoute,
  KioskRoute,
  TableQrRoute,
  KioskLinkRoute,
  KioskDevicesRoute,
} from './lazy-routes'

/** Rota protegida pela mesma regra de acesso do item de menu correspondente (nav-items). */
function guarded(path: string, element: React.ReactNode): RouteObject {
  return { path: path.slice(1), element: <RequireAccess rule={accessRuleFor(path)}>{element}</RequireAccess> }
}

export function buildRoutes(options: { includeDev?: boolean } = {}): RouteObject[] {
  const includeDev = options.includeDev ?? env.isDev
  const appChildren: RouteObject[] = [
    { index: true, element: <LandingPage /> },
    guarded('/dashboard', <DashboardRoute />),
    guarded('/relatorios', <ReportsRoute />),
    guarded('/pdv', <PdvRoute />),
    guarded('/caixa', <CashRoute />),
    {
      path: 'comandas',
      element: <RequireAccess rule={accessRuleFor('/comandas')}><Outlet /></RequireAccess>,
      children: [
        { index: true, element: <FloorRoute /> },
        { path: ':tabId', element: <TabRoute /> },
      ],
    },
    guarded('/cozinha', <KitchenRoute />),
    guarded('/cozinha/estacoes', <KitchenStationsRoute />),
    guarded('/resumo-do-dia', <DailySummaryRoute />),
    guarded('/totens', <KioskDevicesRoute />),
    {
      path: 'delivery',
      element: <RequireAccess rule={accessRuleFor('/delivery')}><Outlet /></RequireAccess>,
      children: [
        { index: true, element: <DeliveryRoute /> },
        { path: 'config', element: <DeliveryConfigRoute /> },
      ],
    },
    guarded('/plataforma', <PlatformDashboardRoute />),
    {
      path: 'plataforma/empresas',
      element: <RequireAccess rule={accessRuleFor('/plataforma/empresas')}><Outlet /></RequireAccess>,
      children: [
        { index: true, element: <PlatformTenantsRoute /> },
        { path: ':tenantId', element: <PlatformTenantDetailRoute /> },
      ],
    },
    guarded('/plataforma/planos', <PlatformPlansRoute />),
    guarded('/plataforma/auditoria', <PlatformAuditRoute />),
    guarded('/plataforma/administradores', <PlatformAdminsRoute />),
    guarded('/empresa', <CompanyRoute />),
    guarded('/lojas', <StoresRoute />),
    guarded('/usuarios', <UsersRoute />),
    guarded('/auditoria', <AuditRoute />),
    guarded('/catalogo/produtos', <ProductsRoute />),
    guarded('/catalogo/categorias', <CategoriesRoute />),
    guarded('/catalogo/adicionais', <AddonsRoute />),
    guarded('/catalogo/precos', <PricesRoute />),
    guarded('/catalogo/promocoes', <PromotionsRoute />),
    guarded('/estoque', <StockRoute />),
    guarded('/estoque/fornecedores', <SuppliersRoute />),
    guarded('/estoque/compras', <PurchasesRoute />),
    guarded('/clientes', <CustomersRoute />),
    guarded('/financeiro', <FinanceRoute />),
    guarded('/fiscal', <FiscalRoute />),
    guarded('/assistente', <AssistantRoute />),
    guarded('/estoque/reposicao', <ReplenishmentRoute />),
  ]

  if (includeDev) {
    appChildren.push({ path: 'design-system', element: <DesignSystemRoute /> })
  }

  appChildren.push({ path: '*', element: <NotFoundPage /> })

  return [
    { path: LOGIN_PATH, element: <LoginPage />, errorElement: <RouteErrorPage /> },
    { path: 'loja/:slug', element: <StorefrontRoute />, errorElement: <RouteErrorPage /> },
    { path: 'loja/:slug/pedido', element: <TrackingRoute />, errorElement: <RouteErrorPage /> },
    { path: 'loja/:slug/pedido/:code', element: <TrackingRoute />, errorElement: <RouteErrorPage /> },
    { path: 'mesa/:token', element: <TableQrRoute />, errorElement: <RouteErrorPage /> },
    { path: 'totem/:token', element: <KioskLinkRoute />, errorElement: <RouteErrorPage /> },
    {
      element: <RequireAuth />,
      errorElement: <RouteErrorPage />,
      children: [
        { path: CHANGE_PASSWORD_PATH, element: <ChangePasswordPage /> },
        { path: 'tv', element: <RequireAccess rule={accessRuleFor('/tv')}><TvRoute /></RequireAccess> },
        { path: 'quiosque', element: <RequireAccess rule={accessRuleFor('/quiosque')}><KioskRoute /></RequireAccess> },
        { path: '/', element: <AppLayout />, children: appChildren },
      ],
    },
  ]
}

export function createAppRouter() {
  return createBrowserRouter(buildRoutes(), {
    future: {
      v7_relativeSplatPath: true,
      v7_fetcherPersist: true,
      v7_normalizeFormMethod: true,
      v7_partialHydration: true,
      v7_skipActionErrorRevalidation: true,
    },
  })
}
