import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { FileUp, MoreHorizontal, Pencil, Plus, Power, PowerOff, Trash2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { ActiveStatusFilter } from '@/components/data-table/active-status-filter'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { formatMoney } from '@/lib/format'
import { refreshSellableCatalog } from '@/features/pos/api/pos-api'
import { catalogApi, catalogKeys, PRODUCT_TYPES, type Product, type ProductFilters, type ProductSummary } from '../api/catalog-api'
import { categoryFilterOptions } from '../category-options'
import { CatalogImportDialog } from '../components/catalog-import-dialog'
import { ProductFormSheet } from '../components/product-form-sheet'
import { StatusBadge } from '../components/status-badge'

const ALL = 'ALL'

function TagFilter({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const { t } = useTranslation()
  const [draft, setDraft] = React.useState(value)
  const [synced, setSynced] = React.useState(value)
  const timer = React.useRef<number | undefined>(undefined)
  if (value !== synced) {
    setSynced(value)
    setDraft(value)
  }
  return (
    <Input
      value={draft}
      onChange={(event) => {
        const next = event.target.value
        setDraft(next)
        window.clearTimeout(timer.current)
        timer.current = window.setTimeout(() => onChange(next.trim()), 300)
      }}
      placeholder={t('catalog.products.tagPlaceholder')}
      aria-label={t('catalog.tags')}
      className="w-36"
    />
  )
}

function ProductThumb({ url }: { url?: string }) {
  if (!url) return <span className="size-10 shrink-0 rounded-md bg-muted" aria-hidden="true" />
  return <img src={url} alt="" className="size-10 shrink-0 rounded-md object-cover" />
}

function ProductActions({
  product,
  canManage,
  onEdit,
  onToggle,
  onDelete,
}: {
  product: ProductSummary
  canManage: boolean
  onEdit: () => void
  onToggle: () => void
  onDelete: () => void
}) {
  const { t } = useTranslation()
  if (!canManage) return null
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: product.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onToggle}>
          {product.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
          {product.active ? t('common.deactivate') : t('common.activate')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={onDelete}>
          <Trash2 aria-hidden="true" />
          {t('common.delete')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

export function ProductsPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.catalogManage)
  const [filters, setFilters] = React.useState<ProductFilters>({})
  const [sort, setSort] = React.useState('name,asc')
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [editing, setEditing] = React.useState<{
    intent: 'create' | 'edit'
    product?: Product
    loading: boolean
    ingredient?: boolean
  } | null>(null)
  const [toggling, setToggling] = React.useState<ProductSummary | null>(null)
  const [removing, setRemoving] = React.useState<ProductSummary | null>(null)
  const [importOpen, setImportOpen] = React.useState(false)

  const pageParams = { page, size, sort }
  const products = useQuery({
    queryKey: catalogKeys.productList(filters, pageParams),
    queryFn: () => catalogApi.listProducts(filters, pageParams),
    placeholderData: keepPreviousData,
  })
  const categories = useQuery({ queryKey: catalogKeys.categories, queryFn: catalogApi.listCategories, staleTime: 60_000 })

  const updateFilters = (patch: Partial<ProductFilters>) => {
    setFilters((current) => ({ ...current, ...patch }))
    setPage(0)
  }

  const openEdit = async (summary: ProductSummary) => {
    setEditing({ intent: 'edit', loading: true })
    try {
      const product = await catalogApi.getProduct(summary.id)
      setEditing({ intent: 'edit', product, loading: false })
    } catch (error) {
      setEditing(null)
      toastApiError(error)
    }
  }

  const exportCatalog = async (format: 'csv' | 'xlsx') => {
    try {
      await catalogApi.exportCatalog(format)
    } catch (error) {
      toastApiError(error)
    }
  }

  const toggleStatus = async (product: ProductSummary) => {
    await (product.active ? catalogApi.deactivateProduct(product.id) : catalogApi.activateProduct(product.id))
    await queryClient.invalidateQueries({ queryKey: catalogKeys.products })
    await refreshSellableCatalog(queryClient)
    toast.success(product.active ? t('catalog.products.deactivated') : t('catalog.products.activated'))
  }

  const removeProduct = async (product: ProductSummary) => {
    await catalogApi.deleteProduct(product.id)
    await queryClient.invalidateQueries({ queryKey: catalogKeys.products })
    await refreshSellableCatalog(queryClient)
    toast.success(t('catalog.products.deleted'))
  }

  const columns: ColumnDef<ProductSummary, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'name',
      cell: ({ row }) => (
        <div className="flex items-center gap-3">
          <ProductThumb url={row.original.thumbnailUrl} />
          <div className="flex flex-col">
            <span className="flex flex-wrap items-center gap-2 font-medium">
              {row.original.name}
              {!row.original.sellable && <Badge variant="outline">{t('catalog.products.ingredientBadge')}</Badge>}
              {row.original.hasRecipe && <Badge variant="secondary">{t('catalog.products.recipeBadge')}</Badge>}
            </span>
            <span className="text-xs text-muted-foreground">
              {[row.original.categoryName, row.original.codes[0], t('catalog.products.variationCount', { count: row.original.variantCount })]
                .filter(Boolean)
                .join(' · ')}
            </span>
          </div>
        </div>
      ),
    },
    { header: t('catalog.products.type'), cell: ({ row }) => t(`catalog.types.${row.original.type}`) },
    {
      header: t('catalog.price'),
      cell: ({ row }) => {
        if (row.original.minPrice == null) return '—'
        if (row.original.maxPrice != null && String(row.original.maxPrice) !== String(row.original.minPrice)) {
          return `${formatMoney(row.original.minPrice)} – ${formatMoney(row.original.maxPrice)}`
        }
        return formatMoney(row.original.minPrice)
      },
    },
    { header: t('common.status'), accessorKey: 'active', cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => (
        <div className="flex justify-end">
          <ProductActions
            product={row.original}
            canManage={canManage}
            onEdit={() => void openEdit(row.original)}
            onToggle={() => setToggling(row.original)}
            onDelete={() => setRemoving(row.original)}
          />
        </div>
      ),
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('catalog.products.title')}
        description={t('catalog.products.description')}
        actions={
          canManage ? (
            <>
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button variant="outline">{t('catalog.import.export')}</Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end">
                  <DropdownMenuItem onSelect={() => void exportCatalog('xlsx')}>{t('catalog.import.exportXlsx')}</DropdownMenuItem>
                  <DropdownMenuItem onSelect={() => void exportCatalog('csv')}>{t('catalog.import.exportCsv')}</DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
              <Button variant="outline" onClick={() => setImportOpen(true)}>
                <FileUp aria-hidden="true" />
                {t('catalog.import.open')}
              </Button>
              <Button variant="outline" onClick={() => setEditing({ intent: 'create', loading: false, ingredient: true })}>
                <Plus aria-hidden="true" />
                {t('catalog.products.newIngredient')}
              </Button>
              <Button onClick={() => setEditing({ intent: 'create', loading: false })}>
                <Plus aria-hidden="true" />
                {t('catalog.products.new')}
              </Button>
            </>
          ) : undefined
        }
      />
      <FilterBar
        search={filters.search ?? ''}
        onSearchChange={(search) => updateFilters({ search: search || undefined })}
        searchPlaceholder={t('catalog.products.searchPlaceholder')}
        onClear={
          filters.search || filters.categoryId || filters.type || filters.sellable !== undefined || filters.active !== undefined || filters.tag || sort !== 'name,asc'
            ? () => {
                setFilters({})
                setSort('name,asc')
                setPage(0)
              }
            : undefined
        }
      >
        <Select
          value={filters.categoryId ?? ALL}
          onValueChange={(value) => updateFilters({ categoryId: value === ALL ? undefined : value })}
        >
          <SelectTrigger className="w-48" aria-label={t('catalog.category')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('catalog.allCategories')}</SelectItem>
            {categoryFilterOptions(categories.data ?? []).map((category) => (
              <SelectItem key={category.value} value={category.value}>
                {category.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        <Select
          value={filters.type ?? ALL}
          onValueChange={(value) => updateFilters({ type: value === ALL ? undefined : (value as ProductFilters['type']) })}
        >
          <SelectTrigger className="w-40" aria-label={t('catalog.products.type')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('catalog.products.typeAll')}</SelectItem>
            {PRODUCT_TYPES.map((type) => (
              <SelectItem key={type} value={type}>
                {t(`catalog.types.${type}`)}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        <ActiveStatusFilter value={filters.active} onChange={(active) => updateFilters({ active })} />
        <Select
          value={filters.sellable === undefined ? ALL : filters.sellable ? 'YES' : 'NO'}
          onValueChange={(value) => updateFilters({ sellable: value === ALL ? undefined : value === 'YES' })}
        >
          <SelectTrigger className="w-48" aria-label={t('catalog.products.sellable')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('catalog.products.sellableAll')}</SelectItem>
            <SelectItem value="YES">{t('catalog.products.sellableYes')}</SelectItem>
            <SelectItem value="NO">{t('catalog.products.sellableNo')}</SelectItem>
          </SelectContent>
        </Select>
        <TagFilter value={filters.tag ?? ''} onChange={(tag) => updateFilters({ tag: tag || undefined })} />
        <Select value={sort} onValueChange={(value) => { setSort(value); setPage(0) }}>
          <SelectTrigger className="w-52" aria-label={t('catalog.products.sortBy')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="name,asc">{t('catalog.products.sortName')}</SelectItem>
            <SelectItem value="createdAt,desc">{t('catalog.products.sortNewest')}</SelectItem>
            <SelectItem value="updatedAt,desc">{t('catalog.products.sortUpdated')}</SelectItem>
          </SelectContent>
        </Select>
      </FilterBar>
      {products.isError ? (
        <QueryError error={products.error} onRetry={() => products.refetch()} retrying={products.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={products.data?.content ?? []}
          getRowId={(product) => product.id}
          loading={products.isPending}
          emptyTitle={t('catalog.products.empty')}
          pagination={{
            page,
            pageSize: size,
            totalElements: products.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(product) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex items-start gap-3">
                <ProductThumb url={product.thumbnailUrl} />
                <div className="flex flex-col gap-1">
                  <span className="font-medium">{product.name}</span>
                  <span className="text-xs text-muted-foreground">{formatMoney(product.minPrice)}</span>
                  <StatusBadge active={product.active} />
                </div>
              </div>
              <ProductActions
                product={product}
                canManage={canManage}
                onEdit={() => void openEdit(product)}
                onToggle={() => setToggling(product)}
                onDelete={() => setRemoving(product)}
              />
            </div>
          )}
        />
      )}
      <ProductFormSheet
        open={editing !== null}
        loading={editing?.loading ?? false}
        onOpenChange={(open) => !open && setEditing(null)}
        product={editing?.product}
        ingredient={editing?.ingredient}
        categories={categories.data ?? []}
        onCreated={(created) => setEditing({ intent: 'edit', product: created, loading: false })}
      />
      <CatalogImportDialog
        open={importOpen}
        onOpenChange={setImportOpen}
        onImported={() => {
          void queryClient.invalidateQueries({ queryKey: catalogKeys.products })
          void refreshSellableCatalog(queryClient)
        }}
      />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('catalog.products.deactivateTitle') : t('catalog.products.activateTitle')}
        description={
          toggling?.active
            ? t('catalog.products.deactivateDescription', { name: toggling.name })
            : t('catalog.products.activateDescription', { name: toggling?.name ?? '' })
        }
        destructive={toggling?.active}
        confirmLabel={toggling?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => !open && setRemoving(null)}
        title={t('catalog.products.deleteTitle')}
        description={t('catalog.products.deleteDescription', { name: removing?.name ?? '' })}
        destructive
        confirmLabel={t('common.delete')}
        onConfirm={() => (removing ? removeProduct(removing) : undefined)}
      />
    </div>
  )
}
