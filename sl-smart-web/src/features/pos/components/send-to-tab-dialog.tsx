import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { diningApi, diningKeys, type Tab } from '@/features/dining/api/dining-api'

export interface SendToTabLine {
  variantId: string
  quantity: number
  notes: string
  addonIds: string[]
}

async function appendCart(tabId: string, lines: SendToTabLine[]): Promise<Tab> {
  let tab = await diningApi.getTab(tabId)
  const before = new Set(tab.items.map((item) => item.id))
  for (const line of lines) {
    tab = await diningApi.addItem(tabId, {
      variantId: line.variantId,
      quantity: String(line.quantity),
      notes: line.notes || undefined,
      addonIds: line.addonIds,
    })
  }
  const kitchenIds = tab.items
    .filter((item) => !before.has(item.id) && item.status === 'PENDING' && item.sendToKitchen)
    .map((item) => item.id)
  if (kitchenIds.length > 0) {
    tab = await diningApi.send(tabId, kitchenIds)
  }
  return tab
}

export function SendToTabDialog({
  open,
  onOpenChange,
  lines,
  onDone,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  lines: SendToTabLine[]
  onDone: (tab: Tab) => void
}) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [busyId, setBusyId] = React.useState<string | null>(null)

  const tabs = useQuery({
    queryKey: diningKeys.tabs('OPEN'),
    queryFn: () => diningApi.listTabs('OPEN', { page: 0, size: 50 }),
    enabled: open,
  })
  const tables = useQuery({
    queryKey: diningKeys.tables,
    queryFn: diningApi.listTables,
    enabled: open,
  })

  const refreshDining = async () => {
    await queryClient.invalidateQueries({ queryKey: diningKeys.tables })
    await queryClient.invalidateQueries({ queryKey: diningKeys.tabs() })
  }

  const send = useMutation({
    mutationFn: async (target: { tabId?: string; open?: Record<string, unknown> }) => {
      const tabId = target.tabId
        ?? (await diningApi.open(target.open!)).id
      return appendCart(tabId, lines)
    },
    onSuccess: async (tab) => {
      await refreshDining()
      onDone(tab)
      onOpenChange(false)
      toast.success(t('pos.sentToTab', { number: tab.number }), {
        action: {
          label: t('pos.openTab'),
          onClick: () => navigate(`/comandas/${tab.id}`),
        },
      })
    },
    onError: (error) => toastApiError(error),
    onSettled: () => setBusyId(null),
  })

  const freeTables = (tables.data ?? []).filter((table) => table.active && table.status === 'FREE')
  const openTabs = tabs.data?.content ?? []

  const run = (id: string, target: { tabId?: string; open?: Record<string, unknown> }) => {
    setBusyId(id)
    send.mutate(target)
  }

  return (
    <Dialog open={open} onOpenChange={(next) => { if (!send.isPending) onOpenChange(next) }}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{t('pos.sendToTabTitle')}</DialogTitle>
          <DialogDescription>{t('pos.sendToTabDescription', { count: lines.length })}</DialogDescription>
        </DialogHeader>
        {tabs.isError ? <QueryError error={tabs.error} onRetry={() => void tabs.refetch()} /> : null}
        <div className="grid gap-4">
          <section className="grid gap-2">
            <h3 className="text-sm font-medium">{t('pos.openTabs')}</h3>
            {tabs.isPending ? (
              <p className="text-sm text-muted-foreground">{t('common.loading')}</p>
            ) : openTabs.length === 0 ? (
              <p className="text-sm text-muted-foreground">{t('pos.noOpenTabs')}</p>
            ) : (
              <ul className="grid gap-2">
                {openTabs.map((tab) => (
                  <li key={tab.id}>
                    <Button
                      type="button"
                      variant="outline"
                      className="h-auto w-full justify-between gap-2 py-3 text-left"
                      disabled={send.isPending}
                      onClick={() => run(tab.id, { tabId: tab.id })}
                    >
                      <span className="min-w-0">
                        <span className="block truncate font-medium">{tab.number}</span>
                        <span className="block truncate text-xs text-muted-foreground">
                          {tab.tableName ?? t(`dining.types.${tab.type}`)}
                          {tab.guestName ? ` · ${tab.guestName}` : ''}
                        </span>
                      </span>
                      <span className="shrink-0 text-xs text-muted-foreground">
                        {busyId === tab.id ? t('common.loading') : t('pos.sendHere')}
                      </span>
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="grid gap-2">
            <h3 className="text-sm font-medium">{t('pos.newTabSection')}</h3>
            <Button
              type="button"
              variant="secondary"
              disabled={send.isPending}
              onClick={() => run('standalone', { open: { type: 'STANDALONE', covers: 1 } })}
            >
              {busyId === 'standalone' ? t('common.loading') : t('pos.newStandaloneTab')}
            </Button>
            {tables.isError ? <QueryError error={tables.error} onRetry={() => void tables.refetch()} /> : null}
            {freeTables.length > 0 ? (
              <ul className="grid grid-cols-2 gap-2">
                {freeTables.map((table) => (
                  <li key={table.id}>
                    <Button
                      type="button"
                      variant="outline"
                      className="w-full"
                      disabled={send.isPending}
                      onClick={() => run(table.id, { open: { type: 'TABLE', tableId: table.id, covers: table.seats } })}
                    >
                      {busyId === table.id ? t('common.loading') : table.name}
                    </Button>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="text-sm text-muted-foreground">{t('pos.noFreeTables')}</p>
            )}
          </section>
          <p className="text-xs text-muted-foreground">
            <Link to="/comandas" className="underline-offset-2 hover:underline" onClick={() => onOpenChange(false)}>
              {t('pos.goFloor')}
            </Link>
          </p>
        </div>
        <DialogFooter>
          <Button type="button" variant="outline" disabled={send.isPending} onClick={() => onOpenChange(false)}>
            {t('common.cancel')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
