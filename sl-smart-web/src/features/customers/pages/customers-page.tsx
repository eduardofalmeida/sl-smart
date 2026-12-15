import * as React from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Download, MoreHorizontal, Pencil, Plus, Power, PowerOff, Send, UserX } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { RecordCard } from '@/components/data-table/record-card'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { StatusBadge } from '@/features/catalog/components/status-badge'
import { formatMoney } from '@/lib/format'
import { customerKeys, customersApi, type Campaign, type Customer } from '../api/customers-api'
import { CustomerFormSheet } from '../components/customer-form-sheet'

export function CustomersPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { can } = useAuthorization()
  const canManage = can(PERMISSIONS.customersManage)
  const [tab, setTab] = React.useState<'customers' | 'campaigns'>('customers')
  const [search, setSearch] = React.useState('')
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [editing, setEditing] = React.useState<{ customer?: Customer } | null>(null)
  const [toggling, setToggling] = React.useState<Customer | null>(null)
  const [anonymizing, setAnonymizing] = React.useState<Customer | null>(null)
  const [sending, setSending] = React.useState<Campaign | null>(null)
  const [title, setTitle] = React.useState('')
  const [body, setBody] = React.useState('')
  const pageParams = { page, size, sort: tab === 'customers' ? 'name,asc' : 'createdAt,desc' }

  const customers = useQuery({
    queryKey: customerKeys.list(search, pageParams),
    queryFn: () => customersApi.list(search, pageParams),
    placeholderData: keepPreviousData,
    enabled: tab === 'customers',
  })
  const campaigns = useQuery({
    queryKey: customerKeys.campaigns(pageParams),
    queryFn: () => customersApi.listCampaigns(pageParams),
    placeholderData: keepPreviousData,
    enabled: tab === 'campaigns',
  })
  const createCampaign = useMutation({
    mutationFn: () => customersApi.createCampaign({ title: title.trim(), body: body.trim() }),
    onSuccess: async () => {
      setTitle('')
      setBody('')
      await queryClient.invalidateQueries({ queryKey: ['campaigns'] })
      toast.success(t('customers.campaignCreated'))
    },
    onError: (error) => toastApiError(error),
  })

  function customerActions(customer: Customer) {
    if (!canManage) return null
    return (
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: customer.name })}>
            <MoreHorizontal aria-hidden="true" />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end">
          <DropdownMenuItem onSelect={() => setEditing({ customer })}>
            <Pencil aria-hidden="true" />
            {t('common.edit')}
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => setToggling(customer)}>
            {customer.active ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
            {customer.active ? t('common.deactivate') : t('common.activate')}
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => void exportCustomer(customer)}>
            <Download aria-hidden="true" />
            {t('customers.export')}
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => setAnonymizing(customer)}>
            <UserX aria-hidden="true" />
            {t('customers.anonymize')}
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    )
  }

  const customerColumns: ColumnDef<Customer, unknown>[] = [
    { header: t('common.name'), accessorKey: 'name' },
    { header: t('customers.document'), accessorKey: 'document', meta: { hideBelow: 'xl' } },
    { header: t('customers.points'), accessorKey: 'loyaltyPoints', meta: { hideBelow: 'xl' } },
    { header: t('customers.creditAvailable'), cell: ({ row }) => formatMoney(row.original.creditAvailable) },
    { header: t('common.status'), cell: ({ row }) => <StatusBadge active={row.original.active} /> },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => <div className="flex justify-end">{customerActions(row.original)}</div>,
    },
  ]

  async function exportCustomer(customer: Customer) {
    try {
      const data = await customersApi.export(customer.id)
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `cliente-${customer.id}.json`
      link.click()
      URL.revokeObjectURL(url)
      toast.success(t('customers.exported'))
    } catch (error) {
      toastApiError(error)
    }
  }

  const campaignColumns: ColumnDef<Campaign, unknown>[] = [
    { header: t('customers.campaignTitle'), accessorKey: 'title' },
    { header: t('common.status'), accessorKey: 'status' },
    { header: t('customers.recipients'), accessorKey: 'recipientCount', meta: { hideBelow: 'lg' } },
    {
      id: 'actions',
      cell: ({ row }) =>
        canManage && row.original.status === 'DRAFT' ? (
          <Button size="sm" variant="outline" onClick={() => setSending(row.original)}>
            <Send aria-hidden="true" />
            {t('customers.send')}
          </Button>
        ) : null,
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('customers.title')}
        description={t('customers.description')}
        actions={
          canManage && tab === 'customers' ? (
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('customers.new')}
            </Button>
          ) : null
        }
      />
      <SegmentedControl
        label={t('customers.title')}
        value={tab}
        onValueChange={setTab}
        options={[
          { value: 'customers', label: t('customers.title') },
          { value: 'campaigns', label: t('customers.campaigns') },
        ]}
      />
      {tab === 'customers' ? (
        <>
          <FilterBar
            search={search}
            onSearchChange={(value) => {
              setSearch(value)
              setPage(0)
            }}
            searchPlaceholder={t('customers.searchPlaceholder')}
          />
          {customers.isError ? (
            <QueryError error={customers.error} onRetry={() => customers.refetch()} retrying={customers.isFetching} />
          ) : (
            <DataTable
              columns={customerColumns}
              data={customers.data?.content ?? []}
              getRowId={(row) => row.id}
              loading={customers.isPending}
              emptyTitle={t('customers.empty')}
              pagination={{
                page,
                pageSize: size,
                totalElements: customers.data?.totalElements ?? 0,
                onPageChange: setPage,
                onPageSizeChange: (next) => {
                  setSize(next)
                  setPage(0)
                },
              }}
              renderMobileCard={(customer) => (
                <RecordCard
                  title={customer.name}
                  action={customerActions(customer)}
                >
                  <span>{formatMoney(customer.creditAvailable)}</span>
                  <StatusBadge active={customer.active} />
                </RecordCard>
              )}
            />
          )}
        </>
      ) : (
        <>
          {canManage && (
            <form
              className="grid gap-3 rounded-lg border p-4"
              onSubmit={(event) => {
                event.preventDefault()
                createCampaign.mutate()
              }}
            >
              <div className="grid gap-2">
                <Label htmlFor="campaign-title">{t('customers.campaignTitle')}</Label>
                <Input id="campaign-title" value={title} onChange={(e) => setTitle(e.target.value)} required />
              </div>
              <div className="grid gap-2">
                <Label htmlFor="campaign-body">{t('customers.campaignBody')}</Label>
                <Textarea id="campaign-body" value={body} onChange={(e) => setBody(e.target.value)} required />
              </div>
              <Button type="submit" loading={createCampaign.isPending} disabled={!title.trim() || !body.trim()}>
                {t('customers.newCampaign')}
              </Button>
            </form>
          )}
          {campaigns.isError ? (
            <QueryError error={campaigns.error} onRetry={() => campaigns.refetch()} retrying={campaigns.isFetching} />
          ) : (
            <DataTable
              columns={campaignColumns}
              data={campaigns.data?.content ?? []}
              getRowId={(row) => row.id}
              loading={campaigns.isPending}
              emptyTitle={t('customers.emptyCampaigns')}
              renderMobileCard={(campaign) => (
                <RecordCard
                  title={campaign.title}
                  action={
                    canManage && campaign.status === 'DRAFT' ? (
                      <Button size="sm" variant="outline" onClick={() => setSending(campaign)}>
                        <Send aria-hidden="true" />
                        {t('customers.send')}
                      </Button>
                    ) : null
                  }
                >
                  <span>{campaign.status}</span>
                  <span>{t('customers.recipients')}: {campaign.recipientCount}</span>
                </RecordCard>
              )}
            />
          )}
        </>
      )}
      <CustomerFormSheet open={!!editing} onOpenChange={(open) => !open && setEditing(null)} customer={editing?.customer} />
      <ConfirmDialog
        open={!!toggling}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.active ? t('customers.deactivateTitle') : t('customers.activateTitle')}
        description={
          toggling?.active
            ? t('customers.deactivateDescription', { name: toggling.name })
            : t('customers.activateDescription', { name: toggling?.name })
        }
        onConfirm={async () => {
          if (!toggling) return
          await (toggling.active ? customersApi.deactivate(toggling.id) : customersApi.activate(toggling.id))
          await queryClient.invalidateQueries({ queryKey: ['customers'] })
          toast.success(toggling.active ? t('customers.deactivated') : t('customers.activated'))
        }}
      />
      <ConfirmDialog
        open={!!anonymizing}
        onOpenChange={(open) => !open && setAnonymizing(null)}
        title={t('customers.anonymizeTitle')}
        description={t('customers.anonymizeDescription', { name: anonymizing?.name })}
        destructive
        onConfirm={async () => {
          if (!anonymizing) return
          await customersApi.anonymize(anonymizing.id)
          await queryClient.invalidateQueries({ queryKey: ['customers'] })
          toast.success(t('customers.anonymized'))
        }}
      />
      <ConfirmDialog
        open={!!sending}
        onOpenChange={(open) => !open && setSending(null)}
        title={t('customers.sendTitle')}
        description={t('customers.sendDescription')}
        onConfirm={async () => {
          if (!sending) return
          await customersApi.sendCampaign(sending.id)
          await queryClient.invalidateQueries({ queryKey: ['campaigns'] })
          toast.success(t('customers.sent'))
        }}
      />
    </div>
  )
}
