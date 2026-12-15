import { useQueries } from '@tanstack/react-query'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { catalogApi, catalogKeys } from '@/features/catalog/api/catalog-api'
import { companyApi, companyKeys } from '@/features/company/api/company-api'
import { deliveryApi, deliveryKeys } from '@/features/delivery/api/delivery-api'
import { cashApi, posKeys } from '@/features/pos/api/pos-api'
import { storesApi, storeKeys } from '@/features/stores/api/stores-api'
import { useSessionStore } from '@/stores/session-store'
import {
  hasOpenDeliveryHours,
  isCompanyReady,
  isStoreProfileReady,
  SETUP_STEPS,
  type SetupStepId,
} from '../lib/setup-checklist'

export interface SetupChecklistStep {
  id: SetupStepId
  to: string
  done: boolean
}

export function useSetupChecklist() {
  const { user, isPlatformAdmin, can } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const storeId = activeStoreId ?? user?.stores[0]?.id ?? null
  const tenantId = user?.tenant?.id ?? null

  const canStore = can(PERMISSIONS.storesManage)
  const canCompany = can(PERMISSIONS.settingsManage)
  const canProducts = can(PERMISSIONS.catalogView) || can(PERMISSIONS.catalogManage)
  const canDelivery = can(PERMISSIONS.deliveryManage)
  const canCash = can(PERMISSIONS.cashierOpen) || can(PERMISSIONS.settingsManage)

  const enabled = Boolean(user && !isPlatformAdmin && tenantId && storeId)

  const [storesQ, companyQ, productsQ, hoursQ, registersQ] = useQueries({
    queries: [
      {
        queryKey: storeKeys.all,
        queryFn: storesApi.list,
        enabled: enabled && canStore,
        staleTime: 30_000,
      },
      {
        queryKey: companyKeys.current,
        queryFn: companyApi.get,
        enabled: enabled && canCompany,
        staleTime: 30_000,
      },
      {
        queryKey: [...catalogKeys.products, 'setup-count'] as const,
        queryFn: () => catalogApi.listProducts({}, { page: 0, size: 1 }),
        enabled: enabled && canProducts,
        staleTime: 30_000,
      },
      {
        queryKey: deliveryKeys.hours,
        queryFn: deliveryApi.hours,
        enabled: enabled && canDelivery,
        staleTime: 30_000,
      },
      {
        queryKey: posKeys.registers,
        queryFn: cashApi.listRegisters,
        enabled: enabled && canCash,
        staleTime: 30_000,
      },
    ],
  })

  const store = storesQ.data?.find((row) => row.id === storeId) ?? storesQ.data?.[0] ?? null

  const doneById: Partial<Record<SetupStepId, boolean>> = {
    store: storesQ.isSuccess ? isStoreProfileReady(store) : false,
    company: companyQ.isSuccess ? isCompanyReady(companyQ.data) : false,
    products: productsQ.isSuccess ? (productsQ.data?.totalElements ?? 0) > 0 : false,
    delivery: hoursQ.isSuccess ? hasOpenDeliveryHours(hoursQ.data) : false,
    cash: registersQ.isSuccess ? (registersQ.data ?? []).some((row) => row.active) : false,
  }

  const allowed: Record<SetupStepId, boolean> = {
    store: canStore,
    company: canCompany,
    products: canProducts,
    delivery: canDelivery,
    cash: canCash,
  }

  const steps: SetupChecklistStep[] = SETUP_STEPS.filter((step) => allowed[step.id]).map((step) => ({
    id: step.id,
    to: step.to,
    done: doneById[step.id] ?? false,
  }))

  const loading =
    enabled &&
    steps.length > 0 &&
    ((canStore && storesQ.isPending) ||
      (canCompany && companyQ.isPending) ||
      (canProducts && productsQ.isPending) ||
      (canDelivery && hoursQ.isPending) ||
      (canCash && registersQ.isPending))

  const doneCount = steps.filter((step) => step.done).length
  const complete = steps.length > 0 && doneCount === steps.length
  const next = steps.find((step) => !step.done) ?? null

  return {
    enabled: enabled && steps.length > 0,
    loading,
    steps,
    doneCount,
    total: steps.length,
    complete,
    next,
    tenantId,
    storeId,
    storeSlug: store?.slug,
  }
}
