import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { format, parseISO } from 'date-fns'
import { formatDateTime, formatMoney, formatQuantity } from '@/lib/format'
import { inventoryApi, inventoryKeys, PURCHASE_STATUSES, type PurchaseOrder } from '../api/inventory-api'
import { LinesDialog } from '../components/lines-dialog'
import { OperationStatus } from '../components/operation-status'
import { PurchaseFormSheet } from '../components/purchase-form-sheet'

const ALL = 'ALL'

function formatDay(value?: string) {
  if (!value) return '—'
  return format(parseISO(value), 'dd/MM/yyyy')
}

export function PurchasesPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canAdjust = can(PERMISSIONS.inventoryAdjust)
  const [status, setStatus] = React.useState<string | undefined>()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [creating, setCreating] = React.useState(false)
  const [detail, setDetail] = React.useState<PurchaseOrder | null>(null)
  const [xmlFile, setXmlFile] = React.useState<File | null>(null)
  const [xmlPreview, setXmlPreview] = React.useState<{ message: string; accessKey: string } | null>(null)
  const [receiving, setReceiving] = React.useState<PurchaseOrder | null>(null)
  const [sending, setSending] = React.useState<PurchaseOrder | null>(null)
  const [cancelling, setCancelling] = React.useState<PurchaseOrder | null>(null)
  const pageParams = { page, size, sort: 'createdAt,desc' }
  const query = useQuery({
    queryKey: inventoryKeys.purchases(status, pageParams),
    queryFn: () => inventoryApi.listPurchases(status, pageParams),
    placeholderData: keepPreviousData,
  })

  const columns: ColumnDef<PurchaseOrder, unknown>[] = [
    { header: t('inventory.number'), accessorKey: 'number' },
    { header: t('inventory.purchases.supplier'), accessorKey: 'supplierName' },
    {
      header: t('common.status'),
      cell: ({ row }) => (
        <OperationStatus status={row.original.status} label={t(`inventory.purchaseStatuses.${row.original.status}`)} />
      ),
    },
    { header: t('inventory.purchases.expectedDate'), meta: { hideBelow: 'lg' }, cell: ({ row }) => formatDay(row.original.expectedDate) },
    { header: t('inventory.when'), meta: { hideBelow: 'xl' }, cell: ({ row }) => formatDateTime(row.original.createdAt) },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) =>
        canAdjust && (row.original.status === 'DRAFT' || row.original.status === 'SENT' || row.original.status === 'PARTIALLY_RECEIVED') ? (
          <div className="flex justify-end gap-2">
            {row.original.status === 'DRAFT' ? (
              <Button
                size="sm"
                variant="outline"
                onClick={(event) => {
                  event.stopPropagation()
                  setSending(row.original)
                }}
              >
                {t('inventory.purchases.send')}
              </Button>
            ) : null}
            <Button
              size="sm"
              onClick={(event) => {
                event.stopPropagation()
                setReceiving(row.original)
              }}
            >
              {t('inventory.purchases.receive')}
            </Button>
            {row.original.status === 'DRAFT' || row.original.status === 'SENT' ? (
              <Button
                size="sm"
                variant="ghost"
                onClick={(event) => {
                  event.stopPropagation()
                  setCancelling(row.original)
                }}
              >
                {t('common.cancel')}
              </Button>
            ) : null}
          </div>
        ) : null,
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('inventory.purchases.title')}
        description={t('inventory.purchases.description')}
        actions={
          canAdjust ? (
            <div className="flex flex-wrap gap-2">
              <Button type="button" variant="outline" asChild>
                <label className="cursor-pointer">
                  <input
                    type="file"
                    accept=".xml,application/xml,text/xml"
                    className="sr-only"
                    onChange={(event) => {
                      const file = event.target.files?.[0]
                      event.target.value = ''
                      if (!file) return
                      void inventoryApi
                        .importPurchaseXml(file, false)
                        .then((preview) => {
                          if (!preview.allItemsMatched || !preview.matchedSupplierId) {
                            toast.message(t('inventory.purchases.xmlRejected'), {
                              description: t('inventory.purchases.xmlPreview', {
                                items: preview.items.length,
                                supplier: preview.matchedSupplierId
                                  ? t('inventory.purchases.xmlSupplierOk')
                                  : t('inventory.purchases.xmlSupplierMissing'),
                              }),
                            })
                            return
                          }
                          setXmlFile(file)
                          const packaged = preview.items.filter((item) => item.packaged).length
                          setXmlPreview({
                            message: packaged
                              ? `${preview.message} ${t('inventory.purchases.xmlPackaged', { count: packaged })}`
                              : preview.message,
                            accessKey: preview.accessKey,
                          })
                        })
                        .catch((error: unknown) => toastApiError(error))
                    }}
                  />
                  {t('inventory.purchases.importXml')}
                </label>
              </Button>
              <Button onClick={() => setCreating(true)}>
                <Plus aria-hidden="true" />
                {t('inventory.purchases.new')}
              </Button>
            </div>
          ) : null
        }
      />
      <Select
        value={status ?? ALL}
        onValueChange={(value) => {
          setStatus(value === ALL ? undefined : value)
          setPage(0)
        }}
      >
        <SelectTrigger className="w-56" aria-label={t('common.status')}>
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value={ALL}>{t('inventory.purchases.allStatuses')}</SelectItem>
          {PURCHASE_STATUSES.map((item) => (
            <SelectItem key={item} value={item}>
              {t(`inventory.purchaseStatuses.${item}`)}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('inventory.purchases.empty')}
          onRowClick={setDetail}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(order) => (
            <RecordCard
              title={`${order.number} · ${order.supplierName}`}
              action={
                canAdjust && (order.status === 'DRAFT' || order.status === 'SENT' || order.status === 'PARTIALLY_RECEIVED') ? (
                  <div className="flex flex-col gap-2">
                    {order.status === 'DRAFT' ? (
                      <Button size="sm" variant="outline" onClick={(event) => { event.stopPropagation(); setSending(order) }}>{t('inventory.purchases.send')}</Button>
                    ) : null}
                    <Button size="sm" onClick={(event) => { event.stopPropagation(); setReceiving(order) }}>{t('inventory.purchases.receive')}</Button>
                    {order.status === 'DRAFT' || order.status === 'SENT' ? (
                      <Button size="sm" variant="ghost" onClick={(event) => { event.stopPropagation(); setCancelling(order) }}>{t('common.cancel')}</Button>
                    ) : null}
                  </div>
                ) : null
              }
            >
              <OperationStatus status={order.status} label={t(`inventory.purchaseStatuses.${order.status}`)} />
              <span>{formatDay(order.expectedDate)}</span>
            </RecordCard>
          )}
        />
      )}
      <LinesDialog
        open={detail !== null}
        onOpenChange={(open) => !open && setDetail(null)}
        title={detail?.number ?? ''}
        description={detail?.supplierName}
        lines={(detail?.items ?? []).map((item) => ({
          id: item.id,
          title: item.displayName || item.variantId,
          detail: [
            item.purchaseUnit
              ? t('inventory.purchases.packagedLine', {
                  quantity: formatQuantity(item.quantity),
                  unit: t(`catalog.units.${item.purchaseUnit}`).toLowerCase(),
                  factor: formatQuantity(item.purchaseFactor ?? '1'),
                })
              : formatQuantity(item.quantity),
            formatMoney(item.unitCost),
            `${t('inventory.purchases.receivedQty')} ${formatQuantity(item.receivedQuantity)}`,
          ].join(' · '),
        }))}
      />
      <ConfirmDialog
        open={xmlPreview !== null}
        onOpenChange={(open) => {
          if (!open) {
            setXmlPreview(null)
            setXmlFile(null)
          }
        }}
        title={t('inventory.purchases.xmlConfirmTitle')}
        description={t('inventory.purchases.xmlConfirmDescription', {
          message: xmlPreview?.message ?? '',
          accessKey: xmlPreview?.accessKey ?? '',
        })}
        onConfirm={async () => {
          if (!xmlFile) return
          const created = await inventoryApi.importPurchaseXml(xmlFile, true)
          toast.success(created.message)
          await queryClient.invalidateQueries({ queryKey: ['purchases'] })
        }}
      />
      <PurchaseFormSheet open={creating} onOpenChange={setCreating} />
      <ConfirmDialog
        open={!!sending}
        onOpenChange={(open) => !open && setSending(null)}
        title={t('inventory.purchases.sendTitle')}
        description={t('inventory.purchases.sendDescription', { number: sending?.number })}
        onConfirm={async () => {
          if (!sending) return
          await inventoryApi.sendPurchase(sending.id)
          await queryClient.invalidateQueries({ queryKey: ['purchases'] })
          toast.success(t('inventory.purchases.sent'))
        }}
      />
      <ConfirmDialog
        open={!!receiving}
        onOpenChange={(open) => !open && setReceiving(null)}
        title={t('inventory.purchases.receiveTitle')}
        description={t('inventory.purchases.receiveDescription', { number: receiving?.number })}
        onConfirm={async () => {
          if (!receiving) return
          const detail = receiving.items.length ? receiving : await inventoryApi.getPurchase(receiving.id)
          await inventoryApi.receivePurchase(
            detail.id,
            detail.items
              .filter((item) => Number(item.quantity) > Number(item.receivedQuantity))
              .map((item) => ({
                itemId: item.id,
                quantity: String(Number(item.quantity) - Number(item.receivedQuantity)),
              })),
          )
          await queryClient.invalidateQueries({ queryKey: ['purchases'] })
          await queryClient.invalidateQueries({ queryKey: ['stock'] })
          toast.success(t('inventory.purchases.received'))
        }}
      />
      <ConfirmDialog
        open={!!cancelling}
        onOpenChange={(open) => !open && setCancelling(null)}
        title={t('inventory.purchases.cancelTitle')}
        description={t('inventory.purchases.cancelDescription', { number: cancelling?.number })}
        destructive
        onConfirm={async () => {
          if (!cancelling) return
          await inventoryApi.cancelPurchase(cancelling.id)
          await queryClient.invalidateQueries({ queryKey: ['purchases'] })
          toast.success(t('inventory.purchases.cancelled'))
        }}
      />
    </div>
  )
}
