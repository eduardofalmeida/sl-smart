import { apiClient } from '@/lib/api/client'
import { compactParams, type Page, type PageParams } from '@/lib/api/types'

export const MEASURE_UNITS = ['UN', 'CX', 'PCT', 'DZ', 'KG', 'G', 'L', 'ML'] as const
export type MeasureUnit = (typeof MEASURE_UNITS)[number]

export const PRODUCT_TYPES = ['STANDARD', 'COMBO'] as const
export type ProductType = (typeof PRODUCT_TYPES)[number]

export const DISCOUNT_TYPES = ['PERCENT', 'AMOUNT', 'FIXED_PRICE'] as const
export type DiscountType = (typeof DISCOUNT_TYPES)[number]

export const DAYS_OF_WEEK = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const
export type WeekDay = (typeof DAYS_OF_WEEK)[number]

export const TARGET_KINDS = ['PRODUCT', 'VARIANT', 'CATEGORY'] as const
export type TargetKind = (typeof TARGET_KINDS)[number]

export type Money = string | number

export interface Category {
  id: string
  parentId?: string
  name: string
  description?: string
  sortOrder: number
  active: boolean
  kitchenStationCode?: string | null
  serviceFeeExempt?: boolean
  productCount: number
  createdAt: string
  updatedAt: string
  version: number
}

export interface CategoryPayload {
  name: string
  parentId?: string
  description?: string
  sortOrder?: number
  kitchenStationCode?: string
  serviceFeeExempt?: boolean
  version?: number
}

export interface AddonOption {
  id: string
  name: string
  price: Money
  active: boolean
  /** Insumo baixado do estoque a cada adicional vendido (D-126). */
  ingredientVariantId?: string
  ingredientQuantity?: Money
  ingredientName?: string
}

export interface AddonGroup {
  id: string
  name: string
  description?: string
  minSelect: number
  maxSelect: number
  active: boolean
  options: AddonOption[]
  productCount: number
  createdAt: string
  updatedAt: string
  version: number
}

export interface AddonGroupPayload {
  name: string
  description?: string
  minSelect: number
  maxSelect: number
  options: Array<{
    id?: string
    name: string
    price: string
    active?: boolean
    ingredientVariantId?: string
    ingredientQuantity?: string
  }>
  version?: number
}

export interface ProductImage {
  id: string
  url: string
  thumbnailUrl: string
  width: number
  height: number
}

export interface RecipeItem {
  ingredientVariantId: string
  ingredientName?: string
  unit?: MeasureUnit
  quantity: Money
  unitCost?: Money
  totalCost?: Money
  /** Como o usuário digitou (ex.: 50 ml de uma garrafa em litros), D-126. */
  inputUnit?: MeasureUnit
  inputQuantity?: Money
}

export interface ComboItem {
  variantId: string
  name?: string
  unit?: MeasureUnit
  quantity: Money
  unitPrice?: Money
}

export interface ProductVariant {
  id: string
  name?: string
  code?: string
  salePrice: Money
  costPrice?: Money
  recipeCost?: Money
  marginPercent?: Money
  active: boolean
  barcodes: string[]
  recipe: RecipeItem[]
  /** Embalagem de compra: 1 purchaseUnit = purchaseFactor unidades de estoque (D-126). */
  purchaseUnit?: MeasureUnit
  purchaseFactor?: Money
}

export interface Product {
  id: string
  categoryId: string
  categoryName: string
  name: string
  description?: string
  type: ProductType
  unit: MeasureUnit
  sellable: boolean
  trackStock: boolean
  minStock?: Money
  ageRestricted: boolean
  sendToKitchen: boolean
  kitchenStationCode?: string | null
  serviceFeeExempt?: boolean
  ncm?: string
  cest?: string
  cfop?: string
  tags: string[]
  active: boolean
  variants: ProductVariant[]
  comboItems: ComboItem[]
  addonGroups: Array<{ id: string; name: string; active: boolean }>
  images: ProductImage[]
  createdAt: string
  updatedAt: string
  version: number
}

export interface ProductSummary {
  id: string
  name: string
  categoryId: string
  categoryName: string
  type: ProductType
  unit: MeasureUnit
  sellable: boolean
  active: boolean
  variantCount: number
  minPrice?: Money
  maxPrice?: Money
  codes: string[]
  tags: string[]
  thumbnailUrl?: string
  hasRecipe?: boolean
  version: number
}

export interface ProductFilters {
  search?: string
  categoryId?: string
  type?: ProductType
  sellable?: boolean
  active?: boolean
  tag?: string
}

export interface ProductPayload {
  categoryId: string
  name: string
  description?: string
  type?: ProductType
  unit: MeasureUnit
  sellable?: boolean
  trackStock?: boolean
  minStock?: string
  ageRestricted?: boolean
  sendToKitchen?: boolean
  kitchenStationCode?: string
  serviceFeeExempt?: boolean
  ncm?: string
  cest?: string
  cfop?: string
  tags?: string[]
  variants: Array<{
    id?: string
    name?: string
    code?: string
    salePrice: string
    costPrice?: string
    active?: boolean
    barcodes?: string[]
    recipe?: Array<{ ingredientVariantId: string; quantity: string; unit?: MeasureUnit }>
    purchaseUnit?: MeasureUnit
    purchaseFactor?: string
  }>
  comboItems?: Array<{ variantId: string; quantity: string }>
  addonGroupIds?: string[]
  version?: number
}

export interface VariantOption {
  variantId: string
  productId: string
  productName: string
  variantName?: string
  displayName: string
  code?: string
  unit: MeasureUnit
  productType: ProductType
  sellable: boolean
  active: boolean
  salePrice: Money
  costPrice?: Money
}

export interface CatalogImportResult {
  createdProducts: number
  updatedProducts: number
  variantRows: number
}

export interface StorePriceRow {
  productId: string
  productName: string
  categoryName: string
  type: ProductType
  unit: MeasureUnit
  active: boolean
  available: boolean
  variants: Array<{
    variantId: string
    name?: string
    code?: string
    active: boolean
    basePrice: Money
    storePrice?: Money
  }>
}

export interface StorePriceUpdatePayload {
  prices?: Array<{ variantId: string; salePrice?: string | null }>
  availability?: Array<{ productId: string; available: boolean }>
}

export interface PriceRuleTarget {
  kind: TargetKind
  id: string
  name?: string
}

export interface PriceRule {
  id: string
  name: string
  description?: string
  discountType: DiscountType
  discountValue: Money
  startDate?: string
  endDate?: string
  daysOfWeek: WeekDay[]
  startTime?: string
  endTime?: string
  active: boolean
  targets: PriceRuleTarget[]
  allStores: boolean
  stores: Array<{ id: string; name: string; slug: string; type: string; active: boolean }>
  createdAt: string
  updatedAt: string
  version: number
}

export interface PriceRulePayload {
  name: string
  description?: string
  discountType: DiscountType
  discountValue: string
  startDate?: string
  endDate?: string
  daysOfWeek?: WeekDay[]
  startTime?: string
  endTime?: string
  targets: Array<{ kind: TargetKind; id: string }>
  storeIds?: string[]
  version?: number
}

export interface PriceRuleFilters {
  search?: string
  active?: boolean
}

function filenameFromDisposition(header: string | undefined, fallback: string): string {
  if (!header) return fallback
  const utf = /filename\*=UTF-8''([^;]+)/i.exec(header)
  if (utf?.[1]) return decodeURIComponent(utf[1])
  const plain = /filename="?([^";]+)"?/i.exec(header)
  return plain?.[1] ?? fallback
}

async function downloadFile(path: string, params: { format: string }, fallback: string): Promise<void> {
  const response = await apiClient.get<Blob>(path, { params, responseType: 'blob' })
  const blob = new Blob([response.data])
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filenameFromDisposition(response.headers['content-disposition'] as string | undefined, fallback)
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

export const catalogKeys = {
  categories: ['catalog', 'categories'] as const,
  addons: ['catalog', 'addons'] as const,
  products: ['catalog', 'products'] as const,
  productList: (filters: ProductFilters, page: PageParams) => ['catalog', 'products', 'list', filters, page] as const,
  product: (id: string) => ['catalog', 'products', id] as const,
  variants: (params: Record<string, unknown>) => ['catalog', 'variants', params] as const,
  storePrices: (filters: ProductFilters, page: PageParams) => ['catalog', 'store-prices', filters, page] as const,
  priceRules: (filters: PriceRuleFilters, page: PageParams) => ['catalog', 'price-rules', filters, page] as const,
}

export const catalogApi = {
  async listCategories(): Promise<Category[]> {
    const { data } = await apiClient.get<Category[]>('/catalog/categories')
    return data
  },
  async createCategory(payload: CategoryPayload): Promise<Category> {
    const { data } = await apiClient.post<Category>('/catalog/categories', payload)
    return data
  },
  async updateCategory(id: string, payload: CategoryPayload): Promise<Category> {
    const { data } = await apiClient.put<Category>(`/catalog/categories/${id}`, payload)
    return data
  },
  async activateCategory(id: string): Promise<Category> {
    const { data } = await apiClient.post<Category>(`/catalog/categories/${id}/activate`)
    return data
  },
  async deactivateCategory(id: string): Promise<Category> {
    const { data } = await apiClient.post<Category>(`/catalog/categories/${id}/deactivate`)
    return data
  },
  async deleteCategory(id: string): Promise<void> {
    await apiClient.delete(`/catalog/categories/${id}`)
  },

  async listAddonGroups(): Promise<AddonGroup[]> {
    const { data } = await apiClient.get<AddonGroup[]>('/catalog/addon-groups')
    return data
  },
  async createAddonGroup(payload: AddonGroupPayload): Promise<AddonGroup> {
    const { data } = await apiClient.post<AddonGroup>('/catalog/addon-groups', payload)
    return data
  },
  async updateAddonGroup(id: string, payload: AddonGroupPayload): Promise<AddonGroup> {
    const { data } = await apiClient.put<AddonGroup>(`/catalog/addon-groups/${id}`, payload)
    return data
  },
  async activateAddonGroup(id: string): Promise<AddonGroup> {
    const { data } = await apiClient.post<AddonGroup>(`/catalog/addon-groups/${id}/activate`)
    return data
  },
  async deactivateAddonGroup(id: string): Promise<AddonGroup> {
    const { data } = await apiClient.post<AddonGroup>(`/catalog/addon-groups/${id}/deactivate`)
    return data
  },
  async deleteAddonGroup(id: string): Promise<void> {
    await apiClient.delete(`/catalog/addon-groups/${id}`)
  },

  async listProducts(filters: ProductFilters, page: PageParams): Promise<Page<ProductSummary>> {
    const { data } = await apiClient.get<Page<ProductSummary>>('/catalog/products', {
      params: compactParams({ ...filters, page: page.page, size: page.size, sort: page.sort ?? 'name,asc' }),
    })
    return data
  },
  async getProduct(id: string): Promise<Product> {
    const { data } = await apiClient.get<Product>(`/catalog/products/${id}`)
    return data
  },
  async createProduct(payload: ProductPayload): Promise<Product> {
    const { data } = await apiClient.post<Product>('/catalog/products', payload)
    return data
  },
  async updateProduct(id: string, payload: ProductPayload): Promise<Product> {
    const { data } = await apiClient.put<Product>(`/catalog/products/${id}`, payload)
    return data
  },
  async activateProduct(id: string): Promise<Product> {
    const { data } = await apiClient.post<Product>(`/catalog/products/${id}/activate`)
    return data
  },
  async deactivateProduct(id: string): Promise<Product> {
    const { data } = await apiClient.post<Product>(`/catalog/products/${id}/deactivate`)
    return data
  },
  async deleteProduct(id: string): Promise<void> {
    await apiClient.delete(`/catalog/products/${id}`)
  },
  async addProductImage(id: string, file: File): Promise<ProductImage[]> {
    const body = new FormData()
    body.append('file', file)
    const { data } = await apiClient.post<ProductImage[]>(`/catalog/products/${id}/images`, body)
    return data
  },
  async removeProductImage(id: string, imageId: string): Promise<ProductImage[]> {
    const { data } = await apiClient.delete<ProductImage[]>(`/catalog/products/${id}/images/${imageId}`)
    return data
  },
  async reorderProductImages(id: string, imageIds: string[], version?: number): Promise<ProductImage[]> {
    const { data } = await apiClient.put<ProductImage[]>(`/catalog/products/${id}/images/order`, { imageIds, version })
    return data
  },
  async searchVariants(params: {
    search?: string
    type?: ProductType
    sellable?: boolean
    trackStock?: boolean
    activeOnly?: boolean
    excludeProductId?: string
    page?: number
    size?: number
  }): Promise<Page<VariantOption>> {
    const { data } = await apiClient.get<Page<VariantOption>>('/catalog/variants', {
      params: compactParams({
        search: params.search,
        type: params.type,
        sellable: params.sellable,
        trackStock: params.trackStock,
        activeOnly: params.activeOnly,
        excludeProductId: params.excludeProductId,
        page: params.page ?? 0,
        size: params.size ?? 20,
      }),
    })
    return data
  },

  async exportCatalog(format: 'csv' | 'xlsx'): Promise<void> {
    await downloadFile('/catalog/export', { format }, `catalogo.${format}`)
  },
  async downloadTemplate(format: 'csv' | 'xlsx'): Promise<void> {
    await downloadFile('/catalog/import/template', { format }, `modelo-catalogo.${format}`)
  },
  async importCatalog(file: File): Promise<CatalogImportResult> {
    const body = new FormData()
    body.append('file', file)
    const { data } = await apiClient.post<CatalogImportResult>('/catalog/import', body, { timeout: 60_000 })
    return data
  },

  async listStorePrices(filters: ProductFilters, page: PageParams): Promise<Page<StorePriceRow>> {
    const { data } = await apiClient.get<Page<StorePriceRow>>('/catalog/store-prices', {
      params: compactParams({ ...filters, page: page.page, size: page.size, sort: 'name,asc' }),
    })
    return data
  },
  async updateStorePrices(payload: StorePriceUpdatePayload): Promise<void> {
    await apiClient.put('/catalog/store-prices', payload)
  },

  async listPriceRules(filters: PriceRuleFilters, page: PageParams): Promise<Page<PriceRule>> {
    const { data } = await apiClient.get<Page<PriceRule>>('/catalog/price-rules', {
      params: compactParams({ ...filters, page: page.page, size: page.size, sort: page.sort ?? 'name,asc' }),
    })
    return data
  },
  async createPriceRule(payload: PriceRulePayload): Promise<PriceRule> {
    const { data } = await apiClient.post<PriceRule>('/catalog/price-rules', payload)
    return data
  },
  async updatePriceRule(id: string, payload: PriceRulePayload): Promise<PriceRule> {
    const { data } = await apiClient.put<PriceRule>(`/catalog/price-rules/${id}`, payload)
    return data
  },
  async activatePriceRule(id: string): Promise<PriceRule> {
    const { data } = await apiClient.post<PriceRule>(`/catalog/price-rules/${id}/activate`)
    return data
  },
  async deactivatePriceRule(id: string): Promise<PriceRule> {
    const { data } = await apiClient.post<PriceRule>(`/catalog/price-rules/${id}/deactivate`)
    return data
  },
}
