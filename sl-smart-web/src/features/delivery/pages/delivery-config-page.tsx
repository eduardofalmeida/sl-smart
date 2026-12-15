import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { NativeSelect } from '@/components/ui/native-select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, MoneyInput } from '@/components/ui/input'
import { Switch } from '@/components/ui/switch'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { maskDecimal, moneyInput, parseDecimal } from '@/lib/format'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { LoyaltyProgramCard } from '@/features/company/components/loyalty-program-card'
import { useSessionStore } from '@/stores/session-store'
import { deliveryApi, deliveryKeys, type StockDeductOn, type WhatsAppProvider } from '../api/delivery-api'
import type { StorefrontTheme } from '../components/storefront-theme'
import { publishStorefrontStatus } from '../lib/storefront-status-sync'
import { CouponPanel, CourierPanel, ZonePanel } from '../components/delivery-records'
import { DeliveryAccessCard } from '../components/delivery-access-card'

type ConfigTab = 'general' | 'hours' | 'zones' | 'couriers' | 'coupons' | 'whatsapp' | 'access'

export function DeliveryConfigPage() {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const queryClient = useQueryClient()
  const [tab, setTab] = React.useState<ConfigTab>('access')
  const settings = useQuery({ queryKey: deliveryKeys.settings, queryFn: deliveryApi.settings })
  const hours = useQuery({ queryKey: deliveryKeys.hours, queryFn: deliveryApi.hours })
  const templates = useQuery({ queryKey: deliveryKeys.templates, queryFn: deliveryApi.templates })
  const integration = useQuery({ queryKey: deliveryKeys.integration, queryFn: deliveryApi.integration })
  const logs = useQuery({ queryKey: deliveryKeys.logs, queryFn: () => deliveryApi.logs() })
  const queueSummary = useQuery({ queryKey: deliveryKeys.queueSummary, queryFn: deliveryApi.queueSummary })

  const invalidate = (key: readonly unknown[]) => void queryClient.invalidateQueries({ queryKey: key })
  const onError = (error: unknown) => toastApiError(error)

  const saveSettings = useMutation({
    mutationFn: deliveryApi.updateSettings,
    onSuccess: () => { toast.success(t('delivery.savedSettings')); invalidate(deliveryKeys.settings) },
    onError,
  })
  const saveHours = useMutation({
    mutationFn: deliveryApi.updateHours,
    onSuccess: () => { toast.success(t('delivery.savedHours')); invalidate(deliveryKeys.hours) },
    onError,
  })

  const tabs: ConfigTab[] = ['access', 'general', 'hours', 'zones', 'couriers', 'coupons', 'whatsapp']

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t('delivery.configTitle')}
        description={t('delivery.configDescription')}
        actions={<Button asChild variant="outline"><Link to="/delivery">{t('delivery.backToBoard')}</Link></Button>}
      />
      <SegmentedControl
        scroll
        label={t('delivery.configure')}
        value={tab}
        onValueChange={setTab}
        options={tabs.map((id) => ({ value: id, label: t(`delivery.configTabs.${id}`) }))}
      />
      {settings.isError ? <QueryError error={settings.error} onRetry={() => void settings.refetch()} /> : null}

      {tab === 'access' ? <DeliveryAccessCard /> : null}

      {tab === 'general' && settings.data ? (
        <>
        <Card>
          <CardHeader><CardTitle>{t('delivery.operation')}</CardTitle></CardHeader>
          <CardContent className="grid gap-3 sm:grid-cols-2">
            <AcceptingOrdersToggle
              acceptingOrders={settings.data.acceptingOrders}
              open={settings.data.open}
              version={settings.data.version}
            />
            <SettingsForm
              initial={settings.data}
              saving={saveSettings.isPending}
              onSave={(body) =>
                saveSettings.mutate({
                  deliveryEnabled: body.deliveryEnabled,
                  pickupEnabled: body.pickupEnabled,
                  minOrderAmount: body.minOrderAmount,
                  prepMinutes: body.prepMinutes,
                  serviceFee: body.serviceFee,
                  stockDeductOn: body.stockDeductOn,
                  requireAdult: body.requireAdult,
                  storefrontTheme: body.storefrontTheme,
                  version: body.version,
                })
              }
            />
          </CardContent>
        </Card>
        {can(PERMISSIONS.settingsManage) ? <LoyaltyProgramCard /> : null}
        </>
      ) : null}

      {tab === 'hours' ? (
      <Card>
        <CardHeader><CardTitle>{t('delivery.hoursTitle')}</CardTitle></CardHeader>
        <CardContent className="grid gap-2">
          {(hours.data ?? Array.from({ length: 7 }, (_, index) => ({
            weekday: index + 1,
            openTime: '10:00',
            closeTime: '22:00',
            closed: false,
          }))).map((day, index, all) => (
            <div key={day.weekday} className="grid gap-2 border-b pb-3 text-sm last:border-b-0">
              <span className="font-medium">{t(`storefront.weekdays.${day.weekday}`)}</span>
              <div className="grid grid-cols-2 gap-2">
              <Input
                type="time"
                value={day.openTime ?? ''}
                onChange={(event) => {
                  const next = [...all]
                  next[index] = { ...day, openTime: event.target.value }
                  if (hours.data) queryClient.setQueryData(deliveryKeys.hours, next)
                }}
                aria-label={t('delivery.opensAt', { day: t(`storefront.weekdays.${day.weekday}`) })}
              />
              <Input
                type="time"
                value={day.closeTime ?? ''}
                onChange={(event) => {
                  const next = [...all]
                  next[index] = { ...day, closeTime: event.target.value }
                  queryClient.setQueryData(deliveryKeys.hours, next)
                }}
                aria-label={t('delivery.closesAt', { day: t(`storefront.weekdays.${day.weekday}`) })}
              />
              </div>
              <label htmlFor={`hour-closed-${day.weekday}`} className="flex h-10 items-center gap-2">
                <Checkbox
                  id={`hour-closed-${day.weekday}`}
                  checked={day.closed}
                  onCheckedChange={(value) => {
                    const next = [...all]
                    next[index] = { ...day, closed: value === true }
                    queryClient.setQueryData(deliveryKeys.hours, next)
                  }}
                />
                {t('delivery.closedDay')}
              </label>
            </div>
          ))}
          <Button
            className="mt-2 w-fit"
            loading={saveHours.isPending}
            onClick={() => saveHours.mutate(hours.data ?? [])}
          >
            {t('delivery.saveHours')}
          </Button>
        </CardContent>
      </Card>
      ) : null}

      {tab === 'zones' ? <ZonePanel /> : null}
      {tab === 'couriers' ? <CourierPanel /> : null}
      {tab === 'coupons' ? <CouponPanel /> : null}

      {tab === 'whatsapp' ? (
      <Card>
        <CardHeader><CardTitle>{t('delivery.whatsappTitle')}</CardTitle></CardHeader>
        <CardContent className="flex flex-col gap-3">
          {integration.data ? (
            <div className="flex flex-wrap items-end gap-3">
              <div className="grid gap-2 text-sm">
                <Label htmlFor="whatsapp-provider">{t('delivery.provider')}</Label>
                <NativeSelect
                  id="whatsapp-provider"
                  className="w-52"
                  defaultValue={integration.data.provider}
                  onChange={(event) => {
                    void deliveryApi.updateIntegration({
                      ...integration.data!,
                      provider: event.target.value as WhatsAppProvider,
                    }).then(() => invalidate(deliveryKeys.integration)).catch(onError)
                  }}
                >
                  <option value="NONE">{t('delivery.providerNone')}</option>
                  <option value="META">Meta Cloud API</option>
                  <option value="EVOLUTION">Evolution</option>
                  <option value="ZAPI">Z-API</option>
                </NativeSelect>
              </div>
              <p className="text-xs text-muted-foreground">
                {t('delivery.credentials', {
                  state: integration.data.credentialsConfigured ? t('delivery.credentialsOn') : t('delivery.credentialsOff'),
                })}
              </p>
            </div>
          ) : null}
          {queueSummary.data ? (
            <p className="text-xs text-muted-foreground">
              {t('delivery.queue', {
                pending: queueSummary.data.pending,
                failed: queueSummary.data.failed,
                fallback: queueSummary.data.fallback,
                sent: queueSummary.data.sent24h,
              })}
            </p>
          ) : null}
          {(templates.data ?? []).map((template) => (
            <div key={template.id} className="grid gap-2">
              <Label htmlFor={template.id}>{template.name}</Label>
              <Textarea
                id={template.id}
                defaultValue={template.body}
                onBlur={(event) => {
                  void deliveryApi.updateTemplate(template.id, { ...template, body: event.target.value })
                    .then(() => toast.success(t('delivery.templateSaved'))).catch(onError)
                }}
              />
            </div>
          ))}
          <div>
            <p className="mb-2 text-sm font-medium">{t('delivery.recentQueue')}</p>
            <ul className="grid gap-2 text-xs text-muted-foreground">
              {(logs.data ?? []).slice(0, 12).map((row) => (
                <li key={row.id} className="flex flex-wrap items-center gap-2">
                  <span>{row.templateCode} · {row.status} · {row.destination}</span>
                  {row.status === 'FAILED' || row.status === 'FALLBACK' || row.status === 'PENDING' ? (
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={() => {
                        void deliveryApi.retryLog(row.id)
                          .then(() => {
                            toast.success(t('delivery.retryRequested'))
                            invalidate(deliveryKeys.logs)
                            invalidate(deliveryKeys.queueSummary)
                          })
                          .catch(onError)
                      }}
                    >
                      {t('delivery.retry')}
                    </Button>
                  ) : null}
                </li>
              ))}
            </ul>
          </div>
        </CardContent>
      </Card>
      ) : null}

    </div>
  )
}

function AcceptingOrdersToggle({
  acceptingOrders,
  open,
  version,
}: {
  acceptingOrders: boolean
  open: boolean
  version: number
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { user } = useAuthorization()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const slug = (user?.stores.find((store) => store.id === activeStoreId) ?? user?.stores[0])?.slug?.trim()
  const save = useMutation({
    mutationFn: (next: boolean) => deliveryApi.setAcceptingOrders({ acceptingOrders: next, version }),
    onSuccess: (data) => {
      toast.success(data.acceptingOrders ? t('delivery.opened') : t('delivery.closedManualToast'))
      queryClient.setQueryData(deliveryKeys.settings, data)
      if (slug) publishStorefrontStatus(slug)
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <div className="sm:col-span-2 flex flex-wrap items-center justify-between gap-3 rounded-lg border px-3 py-3">
      <div>
        <p className="text-sm font-medium">{t('delivery.accepting')}</p>
        <p className="text-xs text-muted-foreground">
          {acceptingOrders ? (open ? t('delivery.openNow') : t('delivery.outsideHours')) : t('delivery.closedManual')}
        </p>
      </div>
      <Switch
        checked={acceptingOrders}
        onCheckedChange={(next) => save.mutate(next)}
        disabled={save.isPending}
        aria-label={t('delivery.accepting')}
      />
    </div>
  )
}

function SettingsForm({
  initial,
  saving,
  onSave,
}: {
  initial: {
    deliveryEnabled: boolean
    pickupEnabled: boolean
    minOrderAmount: string | number
    prepMinutes: number
    serviceFee: string | number
    stockDeductOn: StockDeductOn
    requireAdult: boolean
    storefrontTheme: StorefrontTheme
    version: number
  }
  saving: boolean
  onSave: (body: typeof initial) => void
}) {
  const [minOrder, setMinOrder] = React.useState(moneyInput(initial.minOrderAmount))
  const [fee, setFee] = React.useState(moneyInput(initial.serviceFee))
  const [prep, setPrep] = React.useState(String(initial.prepMinutes))
  const [deliveryEnabled, setDeliveryEnabled] = React.useState(initial.deliveryEnabled)
  const [pickupEnabled, setPickupEnabled] = React.useState(initial.pickupEnabled)
  const [deduct, setDeduct] = React.useState(initial.stockDeductOn)
  const [adult, setAdult] = React.useState(initial.requireAdult)
  const [storefrontTheme, setStorefrontTheme] = React.useState(initial.storefrontTheme)
  const { t } = useTranslation()
  return (
    <>
      <label htmlFor="delivery-enabled" className="flex h-10 items-center gap-2 text-sm">
        <Checkbox id="delivery-enabled" checked={deliveryEnabled} onCheckedChange={(value) => setDeliveryEnabled(value === true)} />
        {t('delivery.deliveryOn')}
      </label>
      <label htmlFor="pickup-enabled" className="flex h-10 items-center gap-2 text-sm">
        <Checkbox id="pickup-enabled" checked={pickupEnabled} onCheckedChange={(value) => setPickupEnabled(value === true)} />
        {t('delivery.pickupOn')}
      </label>
      <div className="grid gap-2">
        <Label htmlFor="min">{t('delivery.minOrder')}</Label>
        <MoneyInput id="min" value={maskDecimal(minOrder, 2)} onChange={(e) => setMinOrder(maskDecimal(e.target.value, 2))} />
      </div>
      <div className="grid gap-2">
        <Label htmlFor="fee">{t('delivery.serviceFee')}</Label>
        <MoneyInput id="fee" value={maskDecimal(fee, 2)} onChange={(e) => setFee(maskDecimal(e.target.value, 2))} />
      </div>
      <div className="grid gap-2">
        <Label htmlFor="prep">{t('delivery.prepMinutes')}</Label>
        <Input id="prep" value={prep} onChange={(e) => setPrep(e.target.value)} />
      </div>
      <div className="grid gap-2 text-sm">
        <Label htmlFor="stock-deduct">{t('delivery.stockDeduct')}</Label>
        <NativeSelect id="stock-deduct" value={deduct} onChange={(e) => setDeduct(e.target.value as StockDeductOn)}>
          <option value="DELIVER">{t('delivery.onDeliver')}</option>
          <option value="ACCEPT">{t('delivery.onAccept')}</option>
        </NativeSelect>
      </div>
      <label htmlFor="require-adult" className="flex h-10 items-center gap-2 text-sm">
        <Checkbox id="require-adult" checked={adult} onCheckedChange={(value) => setAdult(value === true)} />
        {t('delivery.requireAdult')}
      </label>
      <div className="grid gap-2 sm:col-span-2">
        <p className="text-sm font-medium">{t('delivery.storefrontTheme')}</p>
        <SegmentedControl
          label={t('delivery.storefrontTheme')}
          value={storefrontTheme}
          onValueChange={setStorefrontTheme}
          options={[
            { value: 'LIGHT', label: t('theme.light') },
            { value: 'DARK', label: t('theme.dark') },
          ]}
        />
        <p className="text-sm text-muted-foreground">{t('delivery.storefrontThemeHint')}</p>
      </div>
      <Button
        loading={saving}
        onClick={() => onSave({
          ...initial,
          deliveryEnabled,
          pickupEnabled,
          minOrderAmount: parseDecimal(minOrder) ?? '0',
          serviceFee: parseDecimal(fee) ?? '0',
          prepMinutes: Number(prep) || 0,
          stockDeductOn: deduct,
          requireAdult: adult,
          storefrontTheme,
        })}
      >
        {t('delivery.saveOperation')}
      </Button>
    </>
  )
}

