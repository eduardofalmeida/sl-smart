import * as React from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input, MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { CustomerPicker } from '@/features/customers/components/customer-picker'
import type { Customer } from '@/features/customers/api/customers-api'
import type { Page } from '@/lib/api/types'
import { formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { localDay } from '@/lib/period'
import {
  financeApi,
  financeKeys,
  type AccountListParams,
  type AccountPayable,
  type AccountReceivable,
  type AccountStatus,
  type Commission,
  type CostCenter,
  type FinancialCategory,
} from '../api/finance-api'
import { centsToAmount, moneyCents } from '../money'

type AccountFilter = 'OPEN' | 'OVERDUE' | 'SETTLED' | 'CANCELLED' | 'ALL'
type AccountKind = 'receivable' | 'payable'

export function ReceivablesPanel({ canManage, categories, centers }: { canManage: boolean; categories: FinancialCategory[]; centers: CostCenter[] }) {
  return <AccountsPanel canManage={canManage} kind="receivable" categories={categories} centers={centers} />
}

export function PayablesPanel({ canManage, categories, centers }: { canManage: boolean; categories: FinancialCategory[]; centers: CostCenter[] }) {
  return <AccountsPanel canManage={canManage} kind="payable" categories={categories} centers={centers} />
}

export function CommissionsPanel({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [filter, setFilter] = React.useState<AccountFilter>('OPEN')
  const [search, setSearch] = React.useState('')
  const [pending, setPending] = React.useState<Commission | null>(null)
  const params: AccountListParams = {
    page,
    size,
    sort: 'createdAt,desc',
    status: filter === 'ALL' || filter === 'OVERDUE' ? undefined : filter,
    search: search || undefined,
  }
  const query = useQuery({
    queryKey: financeKeys.commissions(params),
    queryFn: () => financeApi.listCommissions(params),
    placeholderData: keepPreviousData,
  })
  const settle = useMutation({
    mutationFn: financeApi.settleCommission,
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['finance'] })
      toast.success(t('finance.settled'))
    },
  })
  const columns: ColumnDef<Commission, unknown>[] = [
    { header: t('finance.party'), cell: ({ row }) => row.original.operatorName || '—' },
    { header: t('finance.amount'), cell: ({ row }) => <span className="tabular-nums">{formatMoney(row.original.amount)}</span> },
    { header: t('common.status'), cell: ({ row }) => <AccountStatusBadge status={row.original.status} reconciled={false} /> },
    {
      id: 'actions',
      cell: ({ row }) =>
        canManage && row.original.status === 'OPEN' ? (
          <div className="flex justify-end">
            <Button size="sm" onClick={() => setPending(row.original)}>{t('finance.settle')}</Button>
          </div>
        ) : null,
    },
  ]
  return (
    <div className="grid gap-4">
      <AccountFilters filter={filter} onFilterChange={(next) => { setFilter(next); setPage(0) }} search={search} onSearchChange={(value) => { setSearch(value); setPage(0) }} hideOverdue />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data?.content ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('finance.emptyCommissions')}
          pagination={{
            page,
            pageSize: size,
            totalElements: query.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => { setSize(next); setPage(0) },
          }}
          renderMobileCard={(commission) => (
            <RecordCard
              title={commission.operatorName || '—'}
              action={
                canManage && commission.status === 'OPEN' ? (
                  <Button size="sm" onClick={() => setPending(commission)}>{t('finance.settle')}</Button>
                ) : null
              }
            >
              <span className="tabular-nums">{formatMoney(commission.amount)}</span>
              <AccountStatusBadge status={commission.status} reconciled={false} />
            </RecordCard>
          )}
        />
      )}
      <ConfirmDialog
        open={Boolean(pending)}
        onOpenChange={(open) => { if (!open) setPending(null) }}
        title={t('finance.settleTitle')}
        description={t('finance.settleDescription', { amount: formatMoney(pending?.amount) })}
        confirmLabel={t('finance.settle')}
        onConfirm={async () => {
          if (pending) await settle.mutateAsync(pending.id)
        }}
      />
    </div>
  )
}

function AccountsPanel({
  canManage,
  kind,
  categories,
  centers,
}: {
  canManage: boolean
  kind: AccountKind
  categories: FinancialCategory[]
  centers: CostCenter[]
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [filter, setFilter] = React.useState<AccountFilter>('OPEN')
  const [search, setSearch] = React.useState('')
  const [settleId, setSettleId] = React.useState<{ id: string; amount: string } | null>(null)
  const [reconcileId, setReconcileId] = React.useState<string | null>(null)
  const params: AccountListParams = {
    page,
    size,
    sort: 'dueDate,asc',
    status: filter === 'ALL' || filter === 'OVERDUE' ? undefined : filter,
    overdue: filter === 'OVERDUE' ? true : undefined,
    search: search || undefined,
  }
  const query = useQuery({
    queryKey: ['finance', kind, params] as const,
    queryFn: (): Promise<Page<AccountReceivable | AccountPayable>> =>
      kind === 'receivable' ? financeApi.listReceivables(params) : financeApi.listPayables(params),
    placeholderData: keepPreviousData,
  })
  const settle = useMutation({
    mutationFn: async (id: string) => {
      if (kind === 'receivable') await financeApi.settleReceivable(id)
      else await financeApi.settlePayable(id)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['finance'] })
      toast.success(t('finance.settled'))
    },
  })
  const reconcile = useMutation({
    mutationFn: async (id: string) => {
      if (kind === 'receivable') await financeApi.reconcileReceivable(id)
      else await financeApi.reconcilePayable(id)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['finance'] })
      toast.success(t('finance.reconciled'))
    },
  })
  const today = localDay(new Date())
  const rows = (query.data?.content ?? []) as Array<AccountReceivable | AccountPayable>
  const pageSum = centsToAmount(rows.reduce((total, row) => total + moneyCents(row.amount), 0))
  const columns: ColumnDef<AccountReceivable | AccountPayable, unknown>[] = [
    {
      header: t('finance.dueDate'),
      cell: ({ row }) => formatDay(row.original.dueDate),
    },
    {
      header: t('finance.party'),
      cell: ({ row }) => partyName(row.original),
    },
    { header: t('finance.accountDescription'), accessorKey: 'description', meta: { hideBelow: 'xl' } },
    {
      header: t('finance.category'),
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => row.original.categoryName || '—',
    },
    {
      header: t('finance.amount'),
      cell: ({ row }) => <span className="tabular-nums">{formatMoney(row.original.amount)}</span>,
    },
    {
      header: t('common.status'),
      cell: ({ row }) => (
        <span className="flex flex-wrap gap-1">
          <AccountStatusBadge status={row.original.status} reconciled={Boolean(row.original.reconciledAt)} />
          {row.original.status === 'OPEN' && row.original.dueDate < today ? <Badge variant="warning">{t('finance.overdue')}</Badge> : null}
        </span>
      ),
    },
    {
      header: t('finance.origin'),
      meta: { hideBelow: 'xl' },
      cell: ({ row }) => t(`finance.origins.${originOf(row.original)}`),
    },
    {
      id: 'actions',
      cell: ({ row }) =>
        canManage ? (
          <div className="flex justify-end gap-1">
            {row.original.status === 'OPEN' ? (
              <Button size="sm" onClick={() => setSettleId({ id: row.original.id, amount: row.original.amount })}>
                {t('finance.settle')}
              </Button>
            ) : null}
            {row.original.status === 'SETTLED' && !row.original.reconciledAt ? (
              <Button size="sm" variant="outline" onClick={() => setReconcileId(row.original.id)}>
                {t('finance.reconcile')}
              </Button>
            ) : null}
          </div>
        ) : null,
    },
  ]

  return (
    <div className="grid gap-4">
      {canManage ? <AccountForm kind={kind} categories={categories} centers={centers} onCreated={() => queryClient.invalidateQueries({ queryKey: ['finance'] })} /> : null}
      <AccountFilters filter={filter} onFilterChange={(next) => { setFilter(next); setPage(0) }} search={search} onSearchChange={(value) => { setSearch(value); setPage(0) }} />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} />
      ) : (
        <>
          <DataTable
            columns={columns}
            data={rows}
            getRowId={(row) => row.id}
            loading={query.isPending}
            emptyTitle={t('finance.empty')}
            getRowClassName={(row) => (row.status === 'OPEN' && row.dueDate < today ? 'bg-warning-surface/70' : undefined)}
            pagination={{
              page,
              pageSize: size,
              totalElements: query.data?.totalElements ?? 0,
              onPageChange: setPage,
              onPageSizeChange: (next) => { setSize(next); setPage(0) },
            }}
            renderMobileCard={(account) => (
              <RecordCard
                title={partyName(account)}
                action={
                  canManage && (account.status === 'OPEN' || (account.status === 'SETTLED' && !account.reconciledAt)) ? (
                    <div className="flex flex-col gap-2">
                      {account.status === 'OPEN' ? (
                        <Button size="sm" onClick={() => setSettleId({ id: account.id, amount: account.amount })}>
                          {t('finance.settle')}
                        </Button>
                      ) : null}
                      {account.status === 'SETTLED' && !account.reconciledAt ? (
                        <Button size="sm" variant="outline" onClick={() => setReconcileId(account.id)}>
                          {t('finance.reconcile')}
                        </Button>
                      ) : null}
                    </div>
                  ) : null
                }
              >
                <span className="tabular-nums">{formatMoney(account.amount)}</span>
                <span>{formatDay(account.dueDate)}</span>
                <AccountStatusBadge status={account.status} reconciled={Boolean(account.reconciledAt)} />
              </RecordCard>
            )}
          />
          {rows.length > 0 ? (
            <p className="text-sm text-muted-foreground">
              {t('finance.amount')}: <span className="tabular-nums text-foreground">{formatMoney(pageSum)}</span>
            </p>
          ) : null}
        </>
      )}
      <ConfirmDialog
        open={Boolean(settleId)}
        onOpenChange={(open) => { if (!open) setSettleId(null) }}
        title={t('finance.settleTitle')}
        description={t('finance.settleDescription', { amount: formatMoney(settleId?.amount) })}
        confirmLabel={t('finance.settle')}
        onConfirm={async () => {
          if (settleId) await settle.mutateAsync(settleId.id)
        }}
      />
      <ConfirmDialog
        open={Boolean(reconcileId)}
        onOpenChange={(open) => { if (!open) setReconcileId(null) }}
        title={t('finance.reconcileTitle')}
        description={t('finance.reconcileDescription')}
        confirmLabel={t('finance.reconcile')}
        onConfirm={async () => {
          if (reconcileId) await reconcile.mutateAsync(reconcileId)
        }}
      />
    </div>
  )
}

function AccountFilters({
  filter,
  onFilterChange,
  search,
  onSearchChange,
  hideOverdue = false,
}: {
  filter: AccountFilter
  onFilterChange: (filter: AccountFilter) => void
  search: string
  onSearchChange: (value: string) => void
  hideOverdue?: boolean
}) {
  const { t } = useTranslation()
  const options = (['OPEN', 'OVERDUE', 'SETTLED', 'CANCELLED', 'ALL'] as const)
    .filter((item) => !(hideOverdue && item === 'OVERDUE'))
    .map((item) => ({ value: item, label: t(`finance.filters.${item}`) }))
  return (
    <div className="grid gap-3">
      <SegmentedControl label={t('common.status')} value={filter} onValueChange={onFilterChange} options={options} scroll />
      <FilterBar search={search} onSearchChange={onSearchChange} searchPlaceholder={t('finance.search')} />
    </div>
  )
}

function AccountForm({
  kind,
  categories,
  centers,
  onCreated,
}: {
  kind: AccountKind
  categories: FinancialCategory[]
  centers: CostCenter[]
  onCreated: () => void
}) {
  const { t } = useTranslation()
  const [open, setOpen] = React.useState(false)
  const [description, setDescription] = React.useState('')
  const [amount, setAmount] = React.useState('')
  const [dueDate, setDueDate] = React.useState(() => localDay(new Date()))
  const [customer, setCustomer] = React.useState<Customer | null>(null)
  const [supplierId, setSupplierId] = React.useState('')
  const [categoryId, setCategoryId] = React.useState('')
  const [costCenterId, setCostCenterId] = React.useState('')
  const [notes, setNotes] = React.useState('')
  const [attachmentName, setAttachmentName] = React.useState('')
  const [recurrence, setRecurrence] = React.useState('')
  const allowed = categories.filter((category) => category.active && (kind === 'receivable' ? category.kind === 'INCOME' : category.kind !== 'INCOME'))
  const activeCenters = centers.filter((center) => center.active)
  const suppliers = useQuery({
    queryKey: financeKeys.suppliers,
    queryFn: financeApi.supplierOptions,
    enabled: kind === 'payable' && open,
  })
  const categoryValue = allowed.some((item) => item.id === categoryId) ? categoryId : allowed[0]?.id ?? ''
  const create = useMutation({
    mutationFn: async () => {
      const payload = {
        categoryId: categoryValue,
        costCenterId: costCenterId || undefined,
        description,
        amount: parseDecimal(amount) ?? '',
        dueDate,
        notes: notes || undefined,
        attachmentName: attachmentName || undefined,
        recurrenceIntervalDays: recurrence ? Number(recurrence) : undefined,
      }
      if (kind === 'receivable') {
        await financeApi.createReceivable({ ...payload, customerId: customer?.id })
      } else {
        await financeApi.createPayable({ ...payload, supplierId: supplierId || undefined })
      }
    },
    onSuccess: () => {
      toast.success(t('finance.created'))
      setOpen(false)
      setDescription('')
      setAmount('')
      setNotes('')
      setAttachmentName('')
      setRecurrence('')
      setCustomer(null)
      onCreated()
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <div className="grid gap-3">
      <div>
        <Button onClick={() => setOpen((current) => !current)}>
          <Plus aria-hidden="true" />
          {t('finance.new')}
        </Button>
      </div>
      {open ? (
        <form
          className="grid gap-3 rounded-lg border p-4 sm:grid-cols-2"
          onSubmit={(event) => {
            event.preventDefault()
            create.mutate()
          }}
        >
          {kind === 'receivable' ? (
            <div className="sm:col-span-2">
              <CustomerPicker value={customer} onChange={setCustomer} id="account-customer" />
            </div>
          ) : (
            <div className="grid gap-2">
              <Label htmlFor="account-supplier">{t('finance.supplier')}</Label>
              <NativeSelect id="account-supplier" value={supplierId} onChange={(event) => setSupplierId(event.target.value)}>
                <option value="">{t('common.select')}</option>
                {(suppliers.data ?? []).map((supplier) => (
                  <option key={supplier.id} value={supplier.id}>{supplier.name}</option>
                ))}
              </NativeSelect>
            </div>
          )}
          <div className="grid gap-2">
            <Label htmlFor="account-category">{t('finance.category')}</Label>
            <NativeSelect id="account-category" value={categoryValue} onChange={(event) => setCategoryId(event.target.value)} required>
              {allowed.map((category) => (
                <option key={category.id} value={category.id}>{category.name}</option>
              ))}
            </NativeSelect>
          </div>
          <div className="grid gap-2">
            <Label htmlFor="account-center">{t('finance.costCenter')}</Label>
            <NativeSelect id="account-center" value={costCenterId} onChange={(event) => setCostCenterId(event.target.value)}>
              <option value="">{t('common.select')}</option>
              {activeCenters.map((center) => (
                <option key={center.id} value={center.id}>{center.name}</option>
              ))}
            </NativeSelect>
          </div>
          <div className="grid gap-2 sm:col-span-2">
            <Label htmlFor="account-description">{t('finance.accountDescription')}</Label>
            <Input id="account-description" value={description} onChange={(event) => setDescription(event.target.value)} required />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="account-amount">{t('finance.amount')}</Label>
            <MoneyInput id="account-amount" value={maskDecimal(amount, 2)} onChange={(event) => setAmount(maskDecimal(event.target.value, 2))} required />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="account-due">{t('finance.dueDate')}</Label>
            <Input id="account-due" type="date" value={dueDate} onChange={(event) => setDueDate(event.target.value)} required />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="account-recurrence">{t('finance.recurrence')}</Label>
            <Input id="account-recurrence" value={recurrence} onChange={(event) => setRecurrence(event.target.value.replace(/\D/g, ''))} inputMode="numeric" />
          </div>
          <div className="grid gap-2">
            <Label htmlFor="account-attachment">{t('finance.attachment')}</Label>
            <Input id="account-attachment" value={attachmentName} onChange={(event) => setAttachmentName(event.target.value)} />
          </div>
          <div className="grid gap-2 sm:col-span-2">
            <Label htmlFor="account-notes">{t('finance.notes')}</Label>
            <Input id="account-notes" value={notes} onChange={(event) => setNotes(event.target.value)} />
          </div>
          <div>
            <Button type="submit" loading={create.isPending} disabled={kind === 'receivable' && !customer}>{t('common.save')}</Button>
          </div>
        </form>
      ) : null}
    </div>
  )
}

function AccountStatusBadge({ status, reconciled }: { status: AccountStatus; reconciled: boolean }) {
  const { t } = useTranslation()
  const variant = status === 'SETTLED' ? 'success' : status === 'CANCELLED' ? 'secondary' : 'warning'
  return (
    <span className="inline-flex gap-1">
      <Badge variant={variant}>{t(`finance.accountStatuses.${status}`)}</Badge>
      {reconciled ? <Badge variant="secondary">{t('finance.reconciledBadge')}</Badge> : null}
    </span>
  )
}

function partyName(account: AccountReceivable | AccountPayable) {
  if ('customerId' in account) return account.customerName || '—'
  return account.supplierName || '—'
}

function originOf(account: AccountReceivable | AccountPayable) {
  if ('saleId' in account && account.saleId) return 'sale'
  if ('purchaseOrderId' in account && account.purchaseOrderId) return 'purchase'
  return 'manual'
}

function formatDay(value: string) {
  const [year, month, day] = value.split('-')
  if (!year || !month || !day) return value
  return `${day}/${month}/${year}`
}
