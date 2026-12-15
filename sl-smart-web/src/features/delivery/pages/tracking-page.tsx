import * as React from 'react'
import { useQuery } from '@tanstack/react-query'
import { MessageCircle, Search } from 'lucide-react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatDateTime, formatMoney, maskPhone } from '@/lib/format'
import { StorefrontFooter } from '../components/storefront-footer'
import { StorefrontThemeScope } from '../components/storefront-theme'
import { deliveryKeys, storefrontApi, type DeliveryStatus } from '../api/delivery-api'
import { digitsOnly, whatsappHref } from '../lib/storefront-contact'

const STATUS_KEYS: DeliveryStatus[] = [
  'NEW', 'ACCEPTED', 'PREPARING', 'READY', 'DISPATCHED', 'DELIVERED', 'REJECTED', 'CANCELLED',
]

function statusLabel(t: (key: string, options?: Record<string, string>) => string, status: string) {
  return t(`storefront.statuses.${status}`)
}

function orderWhatsAppText(number: string, trackingCode: string) {
  return `Olá! Gostaria de falar sobre o pedido ${number} (código ${trackingCode}). `
}

export function TrackingPage() {
  const { t } = useTranslation()
  const { slug = '', code = '' } = useParams()
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const [codeDraft, setCodeDraft] = React.useState(code)
  const [phoneDraft, setPhoneDraft] = React.useState(searchParams.get('phone') ?? '')
  const [phoneQuery, setPhoneQuery] = React.useState(searchParams.get('phone') ?? '')

  const store = useQuery({
    queryKey: deliveryKeys.store(slug),
    queryFn: () => storefrontApi.store(slug),
    enabled: Boolean(slug),
  })

  const order = useQuery({
    queryKey: deliveryKeys.track(slug, code, phoneQuery),
    queryFn: () => storefrontApi.track(slug, code, phoneQuery),
    enabled: Boolean(slug && code && digitsOnly(phoneQuery).length >= 10),
    refetchInterval: code && digitsOnly(phoneQuery).length >= 10 ? 10_000 : false,
  })

  const byPhone = useQuery({
    queryKey: deliveryKeys.trackPhone(slug, phoneQuery),
    queryFn: () => storefrontApi.trackByPhone(slug, phoneQuery),
    enabled: Boolean(slug && digitsOnly(phoneQuery).length >= 10) && !code,
  })

  function submitCode(event: React.FormEvent) {
    event.preventDefault()
    const next = codeDraft.trim()
    if (!next) return
    const phone = digitsOnly(phoneDraft)
    navigate(`/loja/${slug}/pedido/${encodeURIComponent(next)}${phone.length >= 10 ? `?phone=${encodeURIComponent(phone)}` : ''}`)
  }

  function submitPhone(event: React.FormEvent) {
    event.preventDefault()
    const next = digitsOnly(phoneDraft)
    if (next.length < 10) return
    setPhoneQuery(next)
    navigate(`/loja/${slug}/pedido?phone=${encodeURIComponent(next)}`, { replace: true })
  }

  const orderWaText = order.data
    ? orderWhatsAppText(order.data.number, order.data.trackingCode)
    : undefined
  const wa = order.data
    ? whatsappHref(store.data?.whatsapp?.trim() || store.data?.phone, orderWaText)
    : null

  return (
    <div className="flex min-h-screen flex-col bg-muted/30">
      <StorefrontThemeScope theme={store.data?.storefrontTheme} />
      <div className="mx-auto flex w-full max-w-xl flex-1 flex-col gap-6 px-4 py-8">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground">
          <Link className="underline-offset-4 hover:underline" to={`/loja/${slug}`}>
            {t('storefront.backMenu')}
          </Link>
        </p>
        {store.data?.name ? <p className="text-sm font-medium">{store.data.name}</p> : null}
      </div>

      {!code ? (
        <Card>
          <CardHeader>
            <CardTitle>{t('storefront.trackTitle')}</CardTitle>
            <CardDescription>{t('storefront.trackDescription')}</CardDescription>
          </CardHeader>
          <CardContent className="grid gap-6">
            <form className="grid gap-3" onSubmit={submitCode}>
              <Label htmlFor="track-code">{t('storefront.trackByCode')}</Label>
              <Input
                id="track-code"
                value={codeDraft}
                onChange={(event) => setCodeDraft(event.target.value)}
                placeholder={t('storefront.codePlaceholder')}
                autoComplete="off"
                spellCheck={false}
              />
              <Button type="submit" disabled={!codeDraft.trim()}>
                <Search aria-hidden="true" />
                {t('storefront.lookupCode')}
              </Button>
            </form>
            <div className="relative text-center text-xs text-muted-foreground">
              <span className="bg-card px-2">{t('storefront.or')}</span>
              <span className="absolute inset-x-0 top-1/2 -z-10 border-t" aria-hidden="true" />
            </div>
            <form className="grid gap-3" onSubmit={submitPhone}>
              <Label htmlFor="track-phone">{t('storefront.trackByPhone')}</Label>
              <Input
                id="track-phone"
                value={maskPhone(phoneDraft)}
                onChange={(event) => setPhoneDraft(maskPhone(event.target.value))}
                placeholder={t('storefront.phonePlaceholder')}
                inputMode="tel"
                autoComplete="tel"
              />
              <Button type="submit" variant="secondary" disabled={digitsOnly(phoneDraft).length < 10}>
                <Search aria-hidden="true" />
                {t('storefront.lookupPhone')}
              </Button>
            </form>
            {byPhone.isError ? <QueryError error={byPhone.error} onRetry={() => void byPhone.refetch()} /> : null}
            {phoneQuery && byPhone.isSuccess ? (
              byPhone.data.length === 0 ? (
                <p className="text-sm text-muted-foreground">{t('storefront.noOrdersPhone')}</p>
              ) : (
                <ul className="grid gap-2">
                  {byPhone.data.map((row) => (
                    <li key={`${row.number}-${row.createdAt}`} className="flex items-center justify-between gap-2 rounded-lg border px-3 py-3">
                      <span className="min-w-0">
                        <span className="block font-medium">{row.number}</span>
                        <span className="block text-xs text-muted-foreground">
                          {statusLabel(t, row.status)} · {formatDateTime(row.createdAt)}
                        </span>
                      </span>
                      <span className="shrink-0 text-sm">{formatMoney(row.total)}</span>
                    </li>
                  ))}
                </ul>
              )
            ) : null}
          </CardContent>
        </Card>
      ) : (
        <>
          {order.isError ? <QueryError error={order.error} onRetry={() => void order.refetch()} /> : null}
          <Card>
            <CardHeader>
              <CardTitle>{t('storefront.orderTitle', { number: order.data?.number ?? code })}</CardTitle>
              <CardDescription>
                {t('storefront.trackingCode')}: {order.data?.trackingCode ?? code}
              </CardDescription>
            </CardHeader>
            <CardContent className="grid gap-4">
              <p className="text-2xl font-semibold">
                {order.data ? statusLabel(t, order.data.status) : t('common.loading')}
              </p>
              {order.data?.history && order.data.history.length > 0 ? (
                <ol className="grid gap-2 border-l pl-4 text-sm">
                  {order.data.history.map((step, index) => (
                    <li key={`${step.toStatus}-${step.createdAt}-${index}`}>
                      <p className="font-medium">{statusLabel(t, step.toStatus)}</p>
                      <p className="text-muted-foreground">{formatDateTime(step.createdAt)}</p>
                    </li>
                  ))}
                </ol>
              ) : order.data ? (
                <ul className="flex flex-wrap gap-2 text-xs text-muted-foreground">
                  {STATUS_KEYS.filter((status) => {
                    if (['REJECTED', 'CANCELLED'].includes(order.data!.status)) {
                      return status === order.data!.status || status === 'NEW'
                    }
                    const orderIndex = STATUS_KEYS.indexOf(order.data!.status)
                    const index = STATUS_KEYS.indexOf(status)
                    return index >= 0 && index <= orderIndex && !['REJECTED', 'CANCELLED'].includes(status)
                  }).map((status) => (
                    <li
                      key={status}
                      className={
                        status === order.data!.status
                          ? 'rounded-full bg-primary px-2 py-1 text-primary-foreground'
                          : 'rounded-full bg-muted px-2 py-1'
                      }
                    >
                      {statusLabel(t, status)}
                    </li>
                  ))}
                </ul>
              ) : null}
              {order.data ? (
                <>
                  <ul className="grid gap-1 text-sm">
                    {order.data.items.map((item) => (
                      <li key={item.id} className="flex justify-between gap-2">
                        <span>{item.quantity} × {item.displayName}</span>
                        <span>{formatMoney(item.lineTotal)}</span>
                      </li>
                    ))}
                  </ul>
                  <p className="text-right text-lg font-semibold">{formatMoney(order.data.total)}</p>
                  <p className="text-sm text-muted-foreground">
                    {(order.data.payments?.length
                      ? order.data.payments
                      : [{ kind: order.data.paymentKind, amount: order.data.total }]
                    )
                      .map((line) => `${t(`storefront.paymentKinds.${line.kind}`)} ${formatMoney(line.amount)}`)
                      .join(' + ')}
                    {order.data.changeFor
                      ? ` · ${t('storefront.changeLabel', { value: formatMoney(order.data.changeFor) })}`
                      : ''}
                  </p>
                  {order.data.addressLine ? (
                    <p className="text-sm text-muted-foreground">{order.data.addressLine}</p>
                  ) : null}
                  {order.data.rejectReason ? (
                    <p className="text-sm text-destructive">{order.data.rejectReason}</p>
                  ) : null}
                </>
              ) : null}
              <div className="flex flex-col gap-2">
                {wa ? (
                  <Button asChild>
                    <a href={wa} target="_blank" rel="noreferrer">
                      <MessageCircle aria-hidden="true" />
                      {t('storefront.contactStore')}
                    </a>
                  </Button>
                ) : null}
                <Button type="button" variant="outline" asChild>
                  <Link to={`/loja/${slug}/pedido`}>{t('storefront.otherOrder')}</Link>
                </Button>
              </div>
              <p className="text-xs text-muted-foreground">{t('storefront.contactHint')}</p>
            </CardContent>
          </Card>
        </>
      )}
      </div>
      <StorefrontFooter store={store.data} whatsappText={orderWaText} />
    </div>
  )
}
