import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export interface AuditLog {
  id: string
  storeId?: string
  actorType: string
  actorId?: string
  actorEmail?: string
  action: string
  entityType?: string
  entityId?: string
  oldValue?: unknown
  newValue?: unknown
  reason?: string
  requestId?: string
  ipAddress?: string
  createdAt: string
}

export interface AuditFilters {
  action?: string
  entityType?: string
  entityId?: string
  from?: string
  to?: string
}

/** Ações registradas pelo backend (AuditActions). */
export const AUDIT_ACTIONS = [
  'LOGIN_SUCCEEDED',
  'LOGIN_FAILED',
  'ACCOUNT_LOCKED',
  'LOGOUT',
  'REFRESH_TOKEN_REUSE',
  'PASSWORD_CHANGED',
  'PASSWORD_RESET',
  'ACCESS_DENIED',
  'STORE_ACCESS_DENIED',
  'CROSS_TENANT_ACCESS',
  'TENANT_CREATED',
  'TENANT_UPDATED',
  'STORE_CREATED',
  'STORE_UPDATED',
  'STORE_ACTIVATED',
  'STORE_DEACTIVATED',
  'USER_CREATED',
  'USER_UPDATED',
  'USER_ACTIVATED',
  'USER_DEACTIVATED',
  'STORE_LOGO_UPDATED',
  'STORE_LOGO_REMOVED',
  'CATEGORY_CREATED',
  'CATEGORY_UPDATED',
  'CATEGORY_ACTIVATED',
  'CATEGORY_DEACTIVATED',
  'CATEGORY_DELETED',
  'ADDON_GROUP_CREATED',
  'ADDON_GROUP_UPDATED',
  'ADDON_GROUP_ACTIVATED',
  'ADDON_GROUP_DEACTIVATED',
  'ADDON_GROUP_DELETED',
  'PRODUCT_CREATED',
  'PRODUCT_UPDATED',
  'PRODUCT_ACTIVATED',
  'PRODUCT_DEACTIVATED',
  'PRODUCT_DELETED',
  'PRODUCT_IMAGE_ADDED',
  'PRODUCT_IMAGE_REMOVED',
  'STORE_PRICES_UPDATED',
  'PRICE_RULE_CREATED',
  'PRICE_RULE_UPDATED',
  'PRICE_RULE_ACTIVATED',
  'PRICE_RULE_DEACTIVATED',
  'CATALOG_IMPORTED',
  'CATALOG_EXPORTED',
  'STOCK_MOVED',
  'STOCK_TRANSFER_CREATED',
  'STOCK_TRANSFER_RECEIVED',
  'STOCK_TRANSFER_CANCELLED',
  'STOCK_COUNT_CREATED',
  'STOCK_COUNT_UPDATED',
  'STOCK_COUNT_APPLIED',
  'STOCK_COUNT_CANCELLED',
  'SUPPLIER_CREATED',
  'SUPPLIER_UPDATED',
  'SUPPLIER_ACTIVATED',
  'SUPPLIER_DEACTIVATED',
  'PURCHASE_ORDER_CREATED',
  'PURCHASE_ORDER_UPDATED',
  'PURCHASE_ORDER_SENT',
  'PURCHASE_ORDER_RECEIVED',
  'PURCHASE_ORDER_CANCELLED',
  'CASH_REGISTER_CREATED',
  'CASH_REGISTER_UPDATED',
  'CASH_REGISTER_ACTIVATED',
  'CASH_REGISTER_DEACTIVATED',
  'CASH_SESSION_OPENED',
  'CASH_SESSION_CLOSED',
  'CASH_SESSION_REOPENED',
  'CASH_SUPPLY',
  'CASH_WITHDRAW',
  'PAYMENT_METHOD_CREATED',
  'PAYMENT_METHOD_UPDATED',
  'PAYMENT_METHOD_ACTIVATED',
  'PAYMENT_METHOD_DEACTIVATED',
  'SALE_CREATED',
  'SALE_COMPLETED',
  'SALE_CANCELLED',
  'PAYMENT_CONFIRMED',
  'DINING_TABLE_CREATED',
  'DINING_TABLE_UPDATED',
  'DINING_TABLE_ACTIVATED',
  'DINING_TABLE_DEACTIVATED',
  'TAB_OPENED',
  'TAB_UPDATED',
  'TAB_SENT_KITCHEN',
  'TAB_CLOSED',
  'TAB_CANCELLED',
  'TAB_TRANSFERRED',
  'TAB_CUSTOMER_CHANGED',
  'TAB_ITEMS_MOVED',
  'DINING_TABLE_CLOSED',
  'TAB_SERVICE_FEE_CHANGED',
  'SERVICE_FEE_SETTINGS_UPDATED',
  'KITCHEN_STATION_CREATED',
  'KITCHEN_STATION_UPDATED',
  'KITCHEN_STATION_ACTIVATED',
  'KITCHEN_STATION_DEACTIVATED',
  'KITCHEN_TICKET_ADVANCED',
] as const

export const auditKeys = {
  list: (filters: AuditFilters, page: PageParams) => ['audit', filters, page] as const,
}

export const auditApi = {
  async list(filters: AuditFilters, page: PageParams): Promise<Page<AuditLog>> {
    const { data } = await apiClient.get<Page<AuditLog>>('/audit-logs', {
      params: compactParams({ ...filters, page: page.page, size: page.size }),
    })
    return data
  },
}
