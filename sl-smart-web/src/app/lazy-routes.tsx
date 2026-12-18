import { lazy, Suspense, type ComponentType } from 'react'
import { Skeleton } from '@/components/ui/skeleton'

function PageFallback() {
  return (
    <div className="flex flex-col gap-4" aria-busy="true">
      <Skeleton className="h-8 w-48" />
      <Skeleton className="h-40 w-full" />
    </div>
  )
}

function lazyPage(loader: () => Promise<ComponentType>) {
  const Page = lazy(() => loader().then((component) => ({ default: component })))
  return function LazyPage() {
    return (
      <Suspense fallback={<PageFallback />}>
        <Page />
      </Suspense>
    )
  }
}

// `import.meta.env.DEV` é substituído em tempo de build: em produção o import dinâmico é
// eliminado e a vitrine do Design System não é incluída no bundle.
const DesignSystemPage = import.meta.env.DEV
  ? lazyPage(() => import('@/features/design-system/pages/design-system-page').then((m) => m.DesignSystemPage))
  : null

export function DesignSystemRoute() {
  return DesignSystemPage ? <DesignSystemPage /> : null
}

const CompanyPage = lazyPage(() => import('@/features/company/pages/company-page').then((m) => m.CompanyPage))
const StoresPage = lazyPage(() => import('@/features/stores/pages/stores-page').then((m) => m.StoresPage))
const UsersPage = lazyPage(() => import('@/features/users/pages/users-page').then((m) => m.UsersPage))
const AuditPage = lazyPage(() => import('@/features/audit/pages/audit-page').then((m) => m.AuditPage))
const PlatformTenantsPage = lazyPage(() =>
  import('@/features/platform/pages/platform-tenants-page').then((m) => m.PlatformTenantsPage),
)

export function CompanyRoute() {
  return <CompanyPage />
}

export function StoresRoute() {
  return <StoresPage />
}

export function UsersRoute() {
  return <UsersPage />
}

export function AuditRoute() {
  return <AuditPage />
}

export function PlatformTenantsRoute() {
  return <PlatformTenantsPage />
}

const PlatformDashboardPage = lazyPage(() =>
  import('@/features/platform/pages/platform-dashboard-page').then((m) => m.PlatformDashboardPage),
)
const PlatformTenantDetailPage = lazyPage(() =>
  import('@/features/platform/pages/platform-tenant-detail-page').then((m) => m.PlatformTenantDetailPage),
)

export function PlatformDashboardRoute() {
  return <PlatformDashboardPage />
}

export function PlatformTenantDetailRoute() {
  return <PlatformTenantDetailPage />
}

const PlatformPlansPage = lazyPage(() =>
  import('@/features/platform/pages/platform-plans-page').then((m) => m.PlatformPlansPage),
)
const DashboardPage = lazyPage(() => import('@/features/reports/pages/dashboard-page').then((m) => m.DashboardPage))
const ReportsPage = lazyPage(() => import('@/features/reports/pages/reports-page').then((m) => m.ReportsPage))

export function PlatformPlansRoute() {
  return <PlatformPlansPage />
}

const PlatformAuditPage = lazyPage(() =>
  import('@/features/platform/pages/platform-audit-page').then((m) => m.PlatformAuditPage),
)
const PlatformAdminsPage = lazyPage(() =>
  import('@/features/platform/pages/platform-admins-page').then((m) => m.PlatformAdminsPage),
)

export function PlatformAuditRoute() {
  return <PlatformAuditPage />
}

export function PlatformAdminsRoute() {
  return <PlatformAdminsPage />
}

export function DashboardRoute() {
  return <DashboardPage />
}

export function ReportsRoute() {
  return <ReportsPage />
}

const ProductsPage = lazyPage(() => import('@/features/catalog/pages/products-page').then((m) => m.ProductsPage))
const CategoriesPage = lazyPage(() => import('@/features/catalog/pages/categories-page').then((m) => m.CategoriesPage))
const AddonsPage = lazyPage(() => import('@/features/catalog/pages/addons-page').then((m) => m.AddonsPage))
const PricesPage = lazyPage(() => import('@/features/catalog/pages/prices-page').then((m) => m.PricesPage))
const PromotionsPage = lazyPage(() => import('@/features/catalog/pages/promotions-page').then((m) => m.PromotionsPage))

export function ProductsRoute() {
  return <ProductsPage />
}

export function CategoriesRoute() {
  return <CategoriesPage />
}

export function AddonsRoute() {
  return <AddonsPage />
}

export function PricesRoute() {
  return <PricesPage />
}

export function PromotionsRoute() {
  return <PromotionsPage />
}

const StockPage = lazyPage(() => import('@/features/inventory/pages/stock-page').then((m) => m.StockPage))
const SuppliersPage = lazyPage(() => import('@/features/inventory/pages/suppliers-page').then((m) => m.SuppliersPage))
const PurchasesPage = lazyPage(() => import('@/features/inventory/pages/purchases-page').then((m) => m.PurchasesPage))

export function StockRoute() {
  return <StockPage />
}

export function SuppliersRoute() {
  return <SuppliersPage />
}

export function PurchasesRoute() {
  return <PurchasesPage />
}

const PdvPage = lazyPage(() => import('@/features/pos/pages/pdv-page').then((m) => m.PdvPage))
const CashPage = lazyPage(() => import('@/features/pos/pages/cash-page').then((m) => m.CashPage))

export function PdvRoute() {
  return <PdvPage />
}

export function CashRoute() {
  return <CashPage />
}

const FloorPage = lazyPage(() => import('@/features/dining/pages/floor-page').then((m) => m.FloorPage))
const TabPage = lazyPage(() => import('@/features/dining/pages/tab-page').then((m) => m.TabPage))
const KitchenPage = lazyPage(() => import('@/features/dining/pages/kitchen-page').then((m) => m.KitchenPage))
const KitchenStationsPage = lazyPage(() => import('@/features/dining/pages/kitchen-stations-page').then((m) => m.KitchenStationsPage))

export function FloorRoute() {
  return <FloorPage />
}

export function TabRoute() {
  return <TabPage />
}

export function KitchenRoute() {
  return <KitchenPage />
}

export function KitchenStationsRoute() {
  return <KitchenStationsPage />
}

const DailySummaryPage = lazyPage(() =>
  import('@/features/daily-summary/pages/daily-summary-page').then((m) => m.DailySummaryPage),
)

export function DailySummaryRoute() {
  return <DailySummaryPage />
}

const DeliveryPage = lazyPage(() => import('@/features/delivery/pages/delivery-page').then((m) => m.DeliveryPage))
const DeliveryConfigPage = lazyPage(() =>
  import('@/features/delivery/pages/delivery-config-page').then((m) => m.DeliveryConfigPage),
)
const StorefrontPage = lazyPage(() =>
  import('@/features/delivery/pages/storefront-page').then((m) => m.StorefrontPage),
)
const TrackingPage = lazyPage(() => import('@/features/delivery/pages/tracking-page').then((m) => m.TrackingPage))

export function DeliveryRoute() {
  return <DeliveryPage />
}

export function DeliveryConfigRoute() {
  return <DeliveryConfigPage />
}

export function StorefrontRoute() {
  return <StorefrontPage />
}

export function TrackingRoute() {
  return <TrackingPage />
}

const CustomersPage = lazyPage(() => import('@/features/customers/pages/customers-page').then((m) => m.CustomersPage))
const FinancePage = lazyPage(() => import('@/features/finance/pages/finance-page').then((m) => m.FinancePage))

export function CustomersRoute() {
  return <CustomersPage />
}

export function FinanceRoute() {
  return <FinancePage />
}

const FiscalPage = lazyPage(() => import('@/features/fiscal/pages/fiscal-page').then((m) => m.FiscalPage))

export function FiscalRoute() {
  return <FiscalPage />
}

const AssistantPage = lazyPage(() => import('@/features/experience/pages/assistant-page').then((m) => m.AssistantPage))
const ReplenishmentPage = lazyPage(() => import('@/features/experience/pages/replenishment-page').then((m) => m.ReplenishmentPage))
const TvPage = lazyPage(() => import('@/features/experience/pages/tv-page').then((m) => m.TvPage))
const KioskPage = lazyPage(() => import('@/features/experience/pages/kiosk-page').then((m) => m.KioskPage))
const TableQrPage = lazyPage(() => import('@/features/experience/pages/table-qr-page').then((m) => m.TableQrPage))

export function AssistantRoute() {
  return <AssistantPage />
}

export function ReplenishmentRoute() {
  return <ReplenishmentPage />
}

export function TvRoute() {
  return <TvPage />
}

export function KioskRoute() {
  return <KioskPage />
}

export function TableQrRoute() {
  return <TableQrPage />
}

const KioskLinkPage = lazyPage(() => import('@/features/experience/pages/kiosk-link-page').then((m) => m.KioskLinkPage))
const KioskDevicesPage = lazyPage(() =>
  import('@/features/experience/pages/kiosk-devices-page').then((m) => m.KioskDevicesPage),
)

export function KioskLinkRoute() {
  return <KioskLinkPage />
}

export function KioskDevicesRoute() {
  return <KioskDevicesPage />
}
