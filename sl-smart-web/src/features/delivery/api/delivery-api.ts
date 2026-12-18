import { apiClient } from '@/lib/api/client'
import type { Money } from '@/features/catalog/api/catalog-api'
import type { PaymentKind, StoreItem } from '@/features/pos/api/pos-api'
import type { Page } from '@/lib/api/types'

export type Fulfillment = 'DELIVERY' | 'PICKUP'
export type DeliveryStatus =
  | 'NEW'
  | 'ACCEPTED'
  | 'PREPARING'
  | 'READY'
  | 'DISPATCHED'
  | 'DELIVERED'
  | 'REJECTED'
  | 'CANCELLED'
export type StockDeductOn = 'ACCEPT' | 'DELIVER'
export type CouponKind = 'PERCENT' | 'FIXED'
export type WhatsAppProvider = 'NONE' | 'META' | 'EVOLUTION' | 'ZAPI'

export interface PublicStore {
  slug: string
  name: string
  type: string
  phone?: string
  whatsapp?: string
  timezone: string
  primaryColor?: string
  logoUrl?: string
  open: boolean
  deliveryEnabled: boolean
  pickupEnabled: boolean
  minOrderAmount: Money
  prepMinutes: number
  serviceFee: Money
  requireAdult: boolean
  hours: Array<{ weekday: number; openTime?: string; closeTime?: string; closed: boolean }>
  address?: {
    street?: string
    number?: string
    complement?: string
    district?: string
    city?: string
    state?: string
    zipCode?: string
  }
  paymentMethods: Array<{ id: string; name: string; kind: PaymentKind; active: boolean }>
  storefrontTheme?: 'LIGHT' | 'DARK'
}

export interface PublicCategory {
  id: string
  name: string
  parentId?: string | null
  active: boolean
}

export interface PublicItem {
  item: StoreItem
  addonGroups: Array<{
    id: string
    name: string
    minSelect: number
    maxSelect: number
    options: Array<{ id: string; name: string; price: Money; active: boolean }>
  }>
}

export interface DeliveryOrder {
  id: string
  number: string
  trackingCode: string
  status: DeliveryStatus
  fulfillment: Fulfillment
  customerName: string
  customerPhone: string
  customerDocument?: string
  zipCode?: string
  street?: string
  addressNumber?: string
  complement?: string
  district?: string
  city?: string
  state?: string
  addressLine: string
  zoneId?: string
  courierId?: string
  couponId?: string
  subtotal: Money
  discountAmount: Money
  deliveryFee: Money
  serviceFee: Money
  total: Money
  paymentKind: PaymentKind
  changeFor?: Money
  payments?: Array<{ kind: PaymentKind; amount: Money }>
  notes?: string
  adultConfirmed: boolean
  stockState: 'RESERVED' | 'CONSUMED' | 'RELEASED'
  saleId?: string
  rejectReason?: string
  createdAt: string
  acceptedAt?: string
  dispatchedAt?: string
  deliveredAt?: string
  items: Array<{
    id: string
    variantId: string
    displayName: string
    quantity: Money
    unitPrice: Money
    addonTotal: Money
    lineTotal: Money
    notes?: string
    sendToKitchen: boolean
    addons: Array<{ addonId: string; name: string; price: Money }>
  }>
  history: Array<{ fromStatus?: DeliveryStatus; toStatus: DeliveryStatus; notes?: string; createdAt: string }>
  version: number
}

export interface DeliveryQuote {
  fulfillment: Fulfillment
  open: boolean
  subtotal: Money
  discountAmount: Money
  deliveryFee: Money
  serviceFee: Money
  total: Money
  minOrderAmount: Money
  etaMinutes?: number
  zoneId?: string
  zoneName?: string
}

export interface DeliverySettings {
  acceptingOrders: boolean
  open: boolean
  deliveryEnabled: boolean
  pickupEnabled: boolean
  minOrderAmount: Money
  prepMinutes: number
  serviceFee: Money
  stockDeductOn: StockDeductOn
  requireAdult: boolean
  storefrontTheme: 'LIGHT' | 'DARK'
  version: number
}

export interface DeliveryZone {
  id: string
  name: string
  fee: Money
  minOrderAmount: Money
  etaMinutes: number
  postalPrefixes: string
  active: boolean
  sortOrder: number
  version: number
}

export interface Courier {
  id: string
  name: string
  phone?: string
  active: boolean
  version: number
}

export interface Coupon {
  id: string
  code: string
  kind: CouponKind
  amount: Money
  minOrder: Money
  active: boolean
  startsAt?: string
  endsAt?: string
  version: number
}

export interface WhatsAppTemplate {
  id: string
  code: string
  name: string
  body: string
  active: boolean
  version: number
}

export interface WhatsAppIntegration {
  provider: WhatsAppProvider
  enabled: boolean
  extra?: string
  credentialsConfigured: boolean
  version: number
}

export interface WhatsAppQueueSummary {
  pending: number
  failed: number
  fallback: number
  sent24h: number
}

export interface WhatsAppLog {
  id: string
  templateCode: string
  destination: string
  status: 'PENDING' | 'SENT' | 'FAILED' | 'FALLBACK'
  attempts: number
  lastError?: string
  provider?: string
  fallbackUrl?: string
  createdAt: string
}

export interface CheckoutLine {
  variantId: string
  quantity: string
  notes?: string
  addonIds?: string[]
}

export const storefrontApi = {
  store: (slug: string) =>
    apiClient.get<PublicStore>(`/public/stores/${slug}`, { skipAuthHeader: true, skipStoreHeader: true }).then((r) => r.data),
  menu: (slug: string, search?: string, categoryId?: string) =>
    apiClient
      .get<Page<StoreItem>>(`/public/stores/${slug}/menu`, {
        params: { search, categoryId, size: 100 },
        skipAuthHeader: true,
        skipStoreHeader: true,
      })
      .then((r) => r.data),
  categories: (slug: string) =>
    apiClient
      .get<PublicCategory[]>(`/public/stores/${slug}/categories`, { skipAuthHeader: true, skipStoreHeader: true })
      .then((r) => r.data),
  item: (slug: string, variantId: string) =>
    apiClient
      .get<PublicItem>(`/public/stores/${slug}/items/${variantId}`, { skipAuthHeader: true, skipStoreHeader: true })
      .then((r) => r.data),
  quote: (slug: string, body: { fulfillment: Fulfillment; zipCode?: string; couponCode?: string; items: CheckoutLine[] }) =>
    apiClient
      .post<DeliveryQuote>(`/public/stores/${slug}/quote`, body, { skipAuthHeader: true, skipStoreHeader: true })
      .then((r) => r.data),
  checkout: (slug: string, key: string, body: Record<string, unknown>) =>
    apiClient
      .post<DeliveryOrder>(`/public/stores/${slug}/checkout`, body, {
        headers: { 'Idempotency-Key': key },
        skipAuthHeader: true,
        skipStoreHeader: true,
      })
      .then((r) => r.data),
  loyalty: (slug: string, phone: string) =>
    apiClient
      .get<{ enabled?: boolean; points: number; reaisPerPoint?: number }>(`/public/stores/${slug}/loyalty`, {
        params: { phone },
        skipAuthHeader: true,
        skipStoreHeader: true,
      })
      .then((r) => r.data),
  track: (slug: string, code: string, phone: string) =>
    apiClient
      .get<DeliveryOrder>(`/public/stores/${slug}/orders/${code}`, {
        params: { phone },
        skipAuthHeader: true,
        skipStoreHeader: true,
      })
      .then((r) => r.data),
  trackByPhone: (slug: string, phone: string) =>
    apiClient
      .get<Array<{
        number: string
        status: DeliveryStatus
        fulfillment: Fulfillment
        total: Money
        createdAt: string
      }>>(`/public/stores/${slug}/orders`, {
        params: { phone },
        skipAuthHeader: true,
        skipStoreHeader: true,
      })
      .then((r) => r.data),
}

export const deliveryApi = {
  list: (status?: DeliveryStatus) =>
    apiClient.get<DeliveryOrder[]>('/delivery/orders', { params: { status } }).then((r) => r.data),
  get: (id: string) => apiClient.get<DeliveryOrder>(`/delivery/orders/${id}`).then((r) => r.data),
  accept: (id: string) => apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/accept`).then((r) => r.data),
  reject: (id: string, reason?: string) =>
    apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/reject`, { reason }).then((r) => r.data),
  preparing: (id: string) => apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/preparing`).then((r) => r.data),
  ready: (id: string) => apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/ready`).then((r) => r.data),
  dispatch: (id: string, courierId: string) =>
    apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/dispatch`, { courierId }).then((r) => r.data),
  deliver: (id: string, paymentMethodId?: string) =>
    apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/deliver`, { paymentMethodId }).then((r) => r.data),
  stepBack: (id: string, reason: string) =>
    apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/step-back`, { reason }).then((r) => r.data),
  cancel: (id: string, reason?: string) =>
    apiClient.post<DeliveryOrder>(`/delivery/orders/${id}/cancel`, { reason }).then((r) => r.data),
  settings: () => apiClient.get<DeliverySettings>('/delivery/settings').then((r) => r.data),
  updateSettings: (body: Omit<DeliverySettings, 'acceptingOrders' | 'open'>) =>
    apiClient.put<DeliverySettings>('/delivery/settings', body).then((r) => r.data),
  setAcceptingOrders: (body: { acceptingOrders: boolean; version: number }) =>
    apiClient.put<DeliverySettings>('/delivery/accepting-orders', body).then((r) => r.data),
  hours: () => apiClient.get<PublicStore['hours']>('/delivery/hours').then((r) => r.data),
  updateHours: (days: PublicStore['hours']) =>
    apiClient.put<PublicStore['hours']>('/delivery/hours', { days }).then((r) => r.data),
  zones: () => apiClient.get<DeliveryZone[]>('/delivery/zones').then((r) => r.data),
  createZone: (body: Omit<DeliveryZone, 'id' | 'version'> & { version?: number }) =>
    apiClient.post<DeliveryZone>('/delivery/zones', body).then((r) => r.data),
  updateZone: (id: string, body: Omit<DeliveryZone, 'id'>) =>
    apiClient.put<DeliveryZone>(`/delivery/zones/${id}`, body).then((r) => r.data),
  deleteZone: (id: string) => apiClient.delete(`/delivery/zones/${id}`),
  couriers: () => apiClient.get<Courier[]>('/delivery/couriers').then((r) => r.data),
  createCourier: (body: { name: string; phone?: string; active: boolean }) =>
    apiClient.post<Courier>('/delivery/couriers', body).then((r) => r.data),
  updateCourier: (id: string, body: Courier) =>
    apiClient.put<Courier>(`/delivery/couriers/${id}`, body).then((r) => r.data),
  deleteCourier: (id: string) => apiClient.delete(`/delivery/couriers/${id}`),
  coupons: () => apiClient.get<Coupon[]>('/delivery/coupons').then((r) => r.data),
  createCoupon: (body: Omit<Coupon, 'id' | 'version'>) =>
    apiClient.post<Coupon>('/delivery/coupons', body).then((r) => r.data),
  updateCoupon: (id: string, body: Coupon) =>
    apiClient.put<Coupon>(`/delivery/coupons/${id}`, body).then((r) => r.data),
  deleteCoupon: (id: string) => apiClient.delete(`/delivery/coupons/${id}`),
  templates: () => apiClient.get<WhatsAppTemplate[]>('/whatsapp/templates').then((r) => r.data),
  updateTemplate: (id: string, body: WhatsAppTemplate) =>
    apiClient.put<WhatsAppTemplate>(`/whatsapp/templates/${id}`, body).then((r) => r.data),
  integration: () => apiClient.get<WhatsAppIntegration>('/whatsapp/integration').then((r) => r.data),
  updateIntegration: (body: WhatsAppIntegration) =>
    apiClient.put<WhatsAppIntegration>('/whatsapp/integration', body).then((r) => r.data),
  logs: (status?: WhatsAppLog['status']) =>
    apiClient.get<WhatsAppLog[]>('/whatsapp/logs', { params: status ? { status } : undefined }).then((r) => r.data),
  queueSummary: () => apiClient.get<WhatsAppQueueSummary>('/whatsapp/queue/summary').then((r) => r.data),
  retryLog: (id: string) => apiClient.post<WhatsAppLog>(`/whatsapp/logs/${id}/retry`).then((r) => r.data),
}

export const deliveryKeys = {
  board: ['delivery', 'orders'] as const,
  settings: ['delivery', 'settings'] as const,
  hours: ['delivery', 'hours'] as const,
  zones: ['delivery', 'zones'] as const,
  couriers: ['delivery', 'couriers'] as const,
  coupons: ['delivery', 'coupons'] as const,
  templates: ['delivery', 'templates'] as const,
  integration: ['delivery', 'integration'] as const,
  logs: ['delivery', 'logs'] as const,
  queueSummary: ['delivery', 'whatsapp-queue'] as const,
  store: (slug: string) => ['storefront', slug] as const,
  menu: (slug: string, search?: string, categoryId?: string) => ['storefront', slug, 'menu', search, categoryId] as const,
  track: (slug: string, code: string, phone: string) => ['storefront', slug, 'track', code, phone] as const,
  trackPhone: (slug: string, phone: string) => ['storefront', slug, 'trackPhone', phone] as const,
}
