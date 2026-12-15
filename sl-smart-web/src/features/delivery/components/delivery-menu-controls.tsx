import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ExternalLink } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { Switch } from '@/components/ui/switch'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { cn } from '@/lib/utils'
import { useSessionStore } from '@/stores/session-store'
import { deliveryApi, deliveryKeys } from '../api/delivery-api'
import { publishStorefrontStatus } from '../lib/storefront-status-sync'

/** Interruptor de pedidos e atalho da loja pública. `chip` cabe no cabeçalho; `panel` fica na página de Delivery. */
export function DeliveryMenuControls({ variant = 'chip' }: { variant?: 'chip' | 'panel' }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { user, can } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const allowed = can(PERMISSIONS.deliveryManage)
  const summary = user?.stores.find((store) => store.id === activeStoreId) ?? user?.stores[0]
  const slug = summary?.slug?.trim()
  const path = slug ? `/loja/${slug}` : null

  const settings = useQuery({
    queryKey: deliveryKeys.settings,
    queryFn: deliveryApi.settings,
    enabled: allowed && Boolean(summary),
    staleTime: 30_000,
  })

  const toggle = useMutation({
    mutationFn: (acceptingOrders: boolean) => {
      if (!settings.data) throw new Error(t('deliveryMenu.unavailable'))
      return deliveryApi.setAcceptingOrders({ acceptingOrders, version: settings.data.version })
    },
    onSuccess: async (data) => {
      queryClient.setQueryData(deliveryKeys.settings, data)
      toast.success(data.acceptingOrders ? t('deliveryMenu.opened') : t('deliveryMenu.closed'))
      if (slug) {
        publishStorefrontStatus(slug)
        await queryClient.invalidateQueries({ queryKey: deliveryKeys.store(slug) })
      }
    },
    onError: (error) => toastApiError(error),
  })

  if (!allowed) return null

  const accepting = settings.data?.acceptingOrders ?? false
  const openNow = settings.data?.open ?? false
  const statusLabel = !settings.data
    ? t('deliveryMenu.loading')
    : accepting
      ? openNow
        ? t('deliveryMenu.open')
        : t('deliveryMenu.outsideHours')
      : t('deliveryMenu.closedStatus')

  const switchControl = (
    <Switch
      checked={accepting}
      onCheckedChange={(next) => toggle.mutate(next)}
      disabled={!settings.data || toggle.isPending}
      aria-label={t('deliveryMenu.toggle')}
    />
  )

  const storeLink = path ? (
    <a
      href={path}
      target="_blank"
      rel="noreferrer"
      aria-label={t('deliveryMenu.openStore')}
      className={cn(
        'inline-flex items-center justify-center gap-2 rounded-lg text-sm font-medium text-foreground hover:bg-accent focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
        variant === 'chip' ? 'hidden size-10 sm:inline-flex' : 'h-10 px-3',
      )}
    >
      <ExternalLink className="size-4 shrink-0" aria-hidden="true" />
      {variant === 'panel' ? <span className="truncate">{t('deliveryMenu.openStore')}</span> : null}
    </a>
  ) : variant === 'panel' ? (
    <p className="text-xs text-muted-foreground">{t('deliveryMenu.missingSlug')}</p>
  ) : null

  if (variant === 'chip') {
    return (
      <div className="flex items-center gap-1">
        {switchControl}
        <span className="hidden max-w-24 truncate text-xs text-muted-foreground xl:inline">{statusLabel}</span>
        {storeLink}
      </div>
    )
  }

  return (
    <div className="flex items-center gap-3 rounded-lg border bg-card px-3 py-1.5">
      <div className="min-w-0">
        <p className="truncate text-sm font-medium">{t('deliveryMenu.toggle')}</p>
        <p className="truncate text-xs text-muted-foreground">{statusLabel}</p>
      </div>
      {switchControl}
      {storeLink}
    </div>
  )
}
