import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Clock, MapPin, MessageCircle, Phone, Search } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { toastApiError } from '@/lib/toast-api-error'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import type { StoreItem } from '@/features/pos/api/pos-api'
import { ApiError } from '@/lib/api/api-error'
import { lookupCep } from '@/lib/cep'
import { formatMoney, maskCep, maskPhone } from '@/lib/format'
import { cn } from '@/lib/utils'
import {
  CheckoutPaymentFields,
} from '../components/checkout-payment-fields'
import { buildCheckoutPaymentPayload, type CheckoutPaymentValue } from '../checkout-payment'
import { StorefrontFooter } from '../components/storefront-footer'
import { StorefrontThemeScope } from '../components/storefront-theme'
import { whatsappHref } from '../lib/storefront-contact'
import { subscribeStorefrontStatus } from '../lib/storefront-status-sync'
import {
  deliveryKeys,
  storefrontApi,
  type CheckoutLine,
  type Fulfillment,
  type PublicItem,
} from '../api/delivery-api'
import { clock, formatStoreAddress, todayWeekday } from '../lib/storefront-contact'

const WEEKDAY_INDEXES = [1, 2, 3, 4, 5, 6, 7] as const

function brandColor(value?: string) {
  return value && /^#[0-9a-fA-F]{6}$/.test(value) ? value : undefined
}

interface CartLine extends CheckoutLine {
  displayName: string
  unitPrice: string
}

function cartKey(slug: string) {
  return `slsmart.cart.${slug}`
}

function loadCart(slug: string): CartLine[] {
  try {
    const raw = sessionStorage.getItem(cartKey(slug))
    return raw ? (JSON.parse(raw) as CartLine[]) : []
  } catch {
    return []
  }
}

function addonKey(ids?: string[]) {
  return [...(ids ?? [])].sort().join(',')
}

function mergeLine(current: CartLine[], line: CartLine): CartLine[] {
  const index = current.findIndex(
    (row) => row.variantId === line.variantId && addonKey(row.addonIds) === addonKey(line.addonIds),
  )
  if (index < 0) return [...current, line]
  return current.map((row, position) => (
    position === index
      ? { ...row, quantity: String(Number(row.quantity) + Number(line.quantity || 1)) }
      : row
  ))
}

function detailsComplete(input: {
  name: string
  phone: string
  fulfillment: Fulfillment
  zipCode: string
  street: string
  addressNumber: string
  district: string
  city: string
  state: string
}) {
  if (!input.name.trim() || input.phone.replace(/\D/g, '').length < 10) return false
  if (input.fulfillment !== 'DELIVERY') return true
  return input.zipCode.replace(/\D/g, '').length === 8
    && input.street.trim().length > 0
    && input.addressNumber.trim().length > 0
    && input.district.trim().length > 0
    && input.city.trim().length > 0
    && input.state.trim().length === 2
}

export function StorefrontPage() {
  const { t } = useTranslation()
  const { slug = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [search, setSearch] = React.useState('')
  const [categoryId, setCategoryId] = React.useState<string>()
  const [cart, setCart] = React.useState<CartLine[]>(() => loadCart(slug))
  const [fulfillment, setFulfillment] = React.useState<Fulfillment>('DELIVERY')
  const [zipCode, setZipCode] = React.useState('')
  const [cepHint, setCepHint] = React.useState('')
  const cepRequest = React.useRef(0)
  const [couponCode, setCouponCode] = React.useState('')
  const [adult, setAdult] = React.useState(false)
  const [customerName, setCustomerName] = React.useState('')
  const [customerPhone, setCustomerPhone] = React.useState('')
  const [street, setStreet] = React.useState('')
  const [addressNumber, setAddressNumber] = React.useState('')
  const [district, setDistrict] = React.useState('')
  const [city, setCity] = React.useState('')
  const [state, setState] = React.useState('')
  const [notes, setNotes] = React.useState('')
  const [payment, setPayment] = React.useState<CheckoutPaymentValue>({
    paymentKind: 'CASH',
    payments: [{ kind: 'CASH', amount: '0' }],
  })
  const [checkoutStep, setCheckoutStep] = React.useState<'cart' | 'details' | 'payment'>('cart')
  const [redeemPoints, setRedeemPoints] = React.useState(0)
  const [selected, setSelected] = React.useState<StoreItem | null>(null)
  const [addingId, setAddingId] = React.useState<string | null>(null)

  React.useEffect(() => {
    sessionStorage.setItem(cartKey(slug), JSON.stringify(cart))
  }, [cart, slug])

  React.useEffect(() => {
    const digits = zipCode.replace(/\D/g, '')
    if (digits.length !== 8) {
      void Promise.resolve().then(() => setCepHint(''))
      return
    }
    const current = ++cepRequest.current
    void Promise.resolve().then(() => setCepHint('Buscando endereço…'))
    lookupCep(digits)
      .then((found) => {
        if (current !== cepRequest.current) return
        setCepHint('')
        if (found.street) setStreet(found.street)
        if (found.district) setDistrict(found.district)
        if (found.city) setCity(found.city)
        if (found.state) setState(found.state)
        document.getElementById('number')?.focus()
      })
      .catch((error: unknown) => {
        if (current !== cepRequest.current) return
        setCepHint(ApiError.from(error).message)
      })
  }, [zipCode])

  const store = useQuery({
    queryKey: deliveryKeys.store(slug),
    queryFn: () => storefrontApi.store(slug),
    staleTime: 0,
    refetchOnWindowFocus: true,
    refetchInterval: 5_000,
  })
  React.useEffect(() => subscribeStorefrontStatus(slug, () => {
    void queryClient.invalidateQueries({ queryKey: deliveryKeys.store(slug) })
  }), [queryClient, slug])
  const menu = useQuery({
    queryKey: deliveryKeys.menu(slug, search, categoryId),
    queryFn: () => storefrontApi.menu(slug, search || undefined, categoryId),
  })
  const categories = useQuery({ queryKey: [...deliveryKeys.store(slug), 'cats'], queryFn: () => storefrontApi.categories(slug) })
  const item = useQuery({
    queryKey: [...deliveryKeys.store(slug), 'item', selected?.variantId],
    queryFn: () => storefrontApi.item(slug, selected!.variantId),
    enabled: Boolean(selected),
  })
  const quote = useQuery({
    queryKey: ['quote', slug, fulfillment, zipCode, couponCode, cart],
    queryFn: () => storefrontApi.quote(slug, { fulfillment, zipCode, couponCode, items: cart }),
    enabled: cart.length > 0,
    retry: false,
  })
  const loyalty = useQuery({
    queryKey: [...deliveryKeys.store(slug), 'loyalty', customerPhone],
    queryFn: () => storefrontApi.loyalty(slug, customerPhone),
    enabled: customerPhone.replace(/\D/g, '').length >= 10,
    retry: false,
  })

  const loyaltyOn = loyalty.data?.enabled !== false
  const pointValue = loyalty.data?.reaisPerPoint && loyalty.data.reaisPerPoint > 0 ? loyalty.data.reaisPerPoint : 1
  const payableTotal = React.useMemo(() => {
    const base = quote.data?.total != null ? Number(quote.data.total) : 0
    const redeem = loyaltyOn ? Math.max(0, Math.min(redeemPoints, loyalty.data?.points ?? 0)) : 0
    return Math.max(0, base - redeem * pointValue).toFixed(2)
  }, [quote.data?.total, redeemPoints, loyalty.data?.points, loyaltyOn, pointValue])

  const syncedPayment = React.useMemo(() => {
    if (!payableTotal || payment.payments.length !== 1) return payment
    const line = payment.payments[0]
    const kind = line?.kind ?? 'CASH'
    if (line?.amount === payableTotal) return payment
    return { ...payment, payments: [{ kind, amount: payableTotal }] }
  }, [payment, payableTotal])

  const checkout = useMutation({
    mutationFn: () => {
      const payload = buildCheckoutPaymentPayload(syncedPayment, payableTotal)
      if ('error' in payload) {
        throw new ApiError({ message: payload.error, status: 400, code: 'VALIDATION' })
      }
      return storefrontApi.checkout(slug, crypto.randomUUID().replace(/-/g, '').slice(0, 16), {
        fulfillment,
        customerName,
        customerPhone,
        zipCode,
        street,
        addressNumber,
        district,
        city,
        state,
        couponCode: couponCode || undefined,
        paymentKind: payload.paymentKind,
        changeFor: payload.changeFor,
        payments: payload.payments,
        redeemPoints: loyaltyOn && redeemPoints > 0 ? redeemPoints : undefined,
        adultConfirmed: adult,
        notes,
        items: cart,
      })
    },
    onSuccess: (order) => {
      sessionStorage.removeItem(cartKey(slug))
      navigate(`/loja/${slug}/pedido/${order.trackingCode}?phone=${encodeURIComponent(customerPhone.replace(/\D/g, ''))}`)
    },
    onError: (error) => toastApiError(error),
  })

  const canOrder = store.data?.open === true
  const readyForPayment = detailsComplete({
    name: customerName,
    phone: customerPhone,
    fulfillment,
    zipCode,
    street,
    addressNumber,
    district,
    city,
    state,
  })

  const visibleStep = canOrder ? checkoutStep : 'cart'

  function changeQuantity(index: number, next: number) {
    setCart((current) => (
      next < 1
        ? current.filter((_, position) => position !== index)
        : current.map((line, position) => position === index ? { ...line, quantity: String(next) } : line)
    ))
  }

  async function chooseProduct(row: StoreItem) {
    if (!canOrder || addingId) return
    setAddingId(row.variantId)
    try {
      const detail = await queryClient.fetchQuery({
        queryKey: [...deliveryKeys.store(slug), 'item', row.variantId],
        queryFn: () => storefrontApi.item(slug, row.variantId),
      })
      const hasAddons = detail.addonGroups.some((group) => group.options.some((option) => option.active))
      if (!hasAddons) {
        setCart((current) => mergeLine(current, {
          variantId: row.variantId,
          quantity: '1',
          displayName: row.displayName,
          unitPrice: String(row.price),
        }))
        return
      }
      setSelected(row)
    } catch (error) {
      toastApiError(error)
    } finally {
      setAddingId(null)
    }
  }

  const items = menu.data?.content ?? []
  const ageNeeded = cart.some((line) => items.find((row) => row.variantId === line.variantId)?.ageRestricted)
  const profile = store.data
  const wa = whatsappHref(profile?.whatsapp?.trim() || profile?.phone)
  const accent = brandColor(profile?.primaryColor)
  const address = formatStoreAddress(profile?.address)
  const today = profile?.hours.find((row) => row.weekday === todayWeekday())
  const channels = [
    profile?.deliveryEnabled ? t('storefront.channelDelivery') : null,
    profile?.pickupEnabled ? t('storefront.channelPickup') : null,
  ].filter((channel): channel is string => Boolean(channel))

  return (
    <div className="flex min-h-screen flex-col bg-muted/30">
      <StorefrontThemeScope theme={profile?.storefrontTheme} />
      {accent ? <div className="h-2" style={{ backgroundColor: accent }} /> : null}
      <div className="mx-auto w-full max-w-6xl flex-1 px-4 py-6">
      {store.isError ? <QueryError error={store.error} onRetry={() => void store.refetch()} /> : null}
      <header className="mb-6 overflow-hidden rounded-lg border bg-card">
        <div className="grid gap-6 p-6 md:grid-cols-[auto_1fr] md:items-center">
          {profile?.logoUrl ? (
            <img
              src={profile.logoUrl}
              alt={profile.name}
              className="size-28 rounded-lg object-cover ring-1 ring-border"
            />
          ) : (
            <div className="flex size-28 items-center justify-center rounded-lg bg-brand-mark text-3xl font-semibold text-brand-mark-foreground">
              {(profile?.name ?? 'L').slice(0, 1)}
            </div>
          )}
          <div className="grid gap-3">
            <div className="flex flex-wrap items-center gap-2">
              {profile ? (
                <Badge variant={profile.open ? 'success' : 'destructive'}>
                  {profile.open ? t('storefront.openNow') : t('storefront.closedNow')}
                </Badge>
              ) : null}
              {channels.map((channel) => (
                <Badge key={channel} variant="outline">
                  {channel}
                </Badge>
              ))}
            </div>
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="text-sm text-muted-foreground">{t('storefront.eyebrow')}</p>
                <h1 className="text-3xl font-semibold tracking-tight">{profile?.name ?? 'Loja'}</h1>
              </div>
              <div className="flex flex-wrap gap-2">
                {wa ? (
                  <Button asChild>
                    <a href={wa} target="_blank" rel="noreferrer">
                      <MessageCircle aria-hidden="true" />
                      {t('storefront.whatsappCta')}
                    </a>
                  </Button>
                ) : null}
                <Button asChild variant="secondary">
                  <Link to={`/loja/${slug}/pedido`}>
                    <Search aria-hidden="true" />
                    {t('storefront.trackCta')}
                  </Link>
                </Button>
              </div>
            </div>
            <ul className="grid gap-1 text-sm text-muted-foreground sm:grid-cols-2">
              <li className="flex items-center gap-2">
                <Clock className="size-4 shrink-0" aria-hidden="true" />
                {today?.closed || !today?.openTime
                  ? t('storefront.footerClosedToday')
                  : t('storefront.footerHoursToday', { open: clock(today.openTime), close: clock(today.closeTime) })}
                {' · '}
                {t('storefront.prepMinutes', { minutes: profile?.prepMinutes ?? 30 })}
              </li>
              {address ? (
                <li className="flex items-center gap-2">
                  <MapPin className="size-4 shrink-0" aria-hidden="true" />
                  {address}
                </li>
              ) : null}
              {profile?.phone ? (
                <li className="flex items-center gap-2">
                  <Phone className="size-4 shrink-0" aria-hidden="true" />
                  <a href={`tel:${profile.phone}`} className="underline-offset-4 hover:underline">
                    {profile.phone}
                  </a>
                </li>
              ) : null}
            </ul>
            {profile && Number(profile.minOrderAmount) > 0 ? (
              <p className="text-sm">{t('storefront.minOrder', { amount: formatMoney(profile.minOrderAmount) })}</p>
            ) : null}
            {profile && !profile.open ? (
              <p className="text-sm">{t('storefront.closedNotice')}</p>
            ) : null}
          </div>
        </div>
        {profile && profile.hours.length > 0 ? (
          <ul className="grid grid-cols-2 gap-2 border-t px-6 py-4 text-sm sm:grid-cols-4 lg:grid-cols-7">
            {WEEKDAY_INDEXES.map((weekday) => {
              const label = t(`storefront.weekdays.${weekday}`)
              const row = profile.hours.find((hour) => hour.weekday === weekday)
              const current = weekday === todayWeekday()
              return (
                <li key={label} className={current ? 'font-medium text-foreground' : 'text-muted-foreground'}>
                  <span className="block">{label}</span>
                  <span className="block text-xs">
                    {!row || row.closed || !row.openTime ? t('storefront.closedDay') : `${clock(row.openTime)}–${clock(row.closeTime)}`}
                  </span>
                </li>
              )
            })}
          </ul>
        ) : null}
      </header>
      <div className="grid gap-6 lg:grid-cols-[1fr_22rem]">
        <div className="flex flex-col gap-4">
          <Input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder={t('storefront.searchPlaceholder')}
            aria-label={t('storefront.searchPlaceholder')}
          />
          <div className="sticky top-0 z-10 -mx-1 bg-muted/80 px-1 py-2 backdrop-blur">
            <SegmentedControl
              scroll
              size="touch"
              label={t('storefront.categories')}
              value={categoryId ?? 'ALL'}
              onValueChange={(value) => setCategoryId(value === 'ALL' ? undefined : value)}
              options={[
                { value: 'ALL', label: t('storefront.allCategories') },
                ...(categories.data ?? []).map((category) => ({ value: category.id, label: category.name })),
              ]}
            />
          </div>
          {menu.isError ? <QueryError error={menu.error} onRetry={() => void menu.refetch()} /> : null}
          <div className="grid gap-3 sm:grid-cols-2">
            {items.map((row) => (
              <button
                key={row.variantId}
                type="button"
                disabled={!canOrder || addingId === row.variantId}
                className={cn(
                  'overflow-hidden rounded-lg border bg-card text-left',
                  canOrder ? 'transition-colors hover:border-primary' : 'cursor-not-allowed opacity-60',
                )}
                onClick={() => void chooseProduct(row)}
              >
                {row.thumbnailUrl ? (
                  <img src={row.thumbnailUrl} alt="" className="aspect-[4/3] w-full object-cover" />
                ) : null}
                <span className="grid gap-1 p-4">
                  <strong>{row.displayName}</strong>
                  <span className="text-sm font-semibold tabular-nums">{formatMoney(row.price)}</span>
                </span>
              </button>
            ))}
          </div>
        </div>
        <Card className="lg:sticky lg:top-4 lg:self-start">
          <CardHeader>
            <CardTitle>{t('storefront.yourOrder')}</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-col gap-3">
            <div className="flex gap-1 text-xs" role="group" aria-label={t('storefront.checkoutSteps')}>
              {(['cart', 'details', 'payment'] as const).map((step) => {
                const allowed = step === 'cart' || (canOrder && cart.length > 0 && (step === 'details' || readyForPayment))
                return (
                  <Button
                    key={step}
                    type="button"
                    size="sm"
                    variant={visibleStep === step ? 'default' : 'outline'}
                    className="flex-1"
                    onClick={() => { if (allowed) setCheckoutStep(step) }}
                    disabled={!allowed}
                  >
                    {t(`storefront.step.${step}`)}
                  </Button>
                )
              })}
            </div>
            {visibleStep === 'cart' ? (
              <>
                {cart.length === 0 ? <p className="text-sm text-muted-foreground">{t('storefront.emptyCart')}</p> : null}
                {cart.map((line, index) => (
                  <div key={`${line.variantId}-${addonKey(line.addonIds)}`} className="flex items-center justify-between gap-2 text-sm">
                    <span className="min-w-0 flex-1">{line.displayName}</span>
                    <div className="flex items-center gap-1">
                      <Button type="button" size="icon-sm" variant="outline" aria-label={t('storefront.decrease')} onClick={() => changeQuantity(index, Number(line.quantity) - 1)}>
                        −
                      </Button>
                      <span className="w-6 text-center tabular-nums">{line.quantity}</span>
                      <Button type="button" size="icon-sm" variant="outline" aria-label={t('storefront.increase')} disabled={!canOrder} onClick={() => changeQuantity(index, Number(line.quantity) + 1)}>
                        +
                      </Button>
                    </div>
                  </div>
                ))}
                <SegmentedControl
                  size="touch"
                  label={t('storefront.receive')}
                  value={fulfillment}
                  onValueChange={setFulfillment}
                  options={[
                    { value: 'DELIVERY', label: t('storefront.channelDelivery') },
                    { value: 'PICKUP', label: t('storefront.channelPickup') },
                  ]}
                />
                {quote.data ? (
                  <p className="text-sm">
                    Total {formatMoney(quote.data.total)}
                    {quote.data.zoneName ? ` · ${quote.data.zoneName}` : ''}
                  </p>
                ) : null}
                <Button disabled={!canOrder || cart.length === 0} onClick={() => setCheckoutStep('details')}>
                  {t('storefront.continueDetails')}
                </Button>
              </>
            ) : null}
            {visibleStep === 'details' ? (
              <>
                <Label htmlFor="name">Nome</Label>
                <Input id="name" value={customerName} onChange={(e) => setCustomerName(e.target.value)} required />
                <Label htmlFor="phone">WhatsApp</Label>
                <Input id="phone" value={maskPhone(customerPhone)} onChange={(e) => setCustomerPhone(maskPhone(e.target.value))} inputMode="tel" required />
                {fulfillment === 'DELIVERY' ? (
                  <>
                    <Label htmlFor="zip">CEP</Label>
                    <Input id="zip" value={maskCep(zipCode)} onChange={(e) => setZipCode(maskCep(e.target.value))} inputMode="numeric" autoComplete="postal-code" />
                    {cepHint ? <p className="text-xs text-muted-foreground" role="status">{cepHint}</p> : null}
                    <Label htmlFor="street">Endereço</Label>
                    <Input id="street" value={street} onChange={(e) => setStreet(e.target.value)} />
                    <Label htmlFor="number">Número</Label>
                    <Input id="number" value={addressNumber} onChange={(e) => setAddressNumber(e.target.value)} />
                    <Label htmlFor="district">Bairro</Label>
                    <Input id="district" value={district} onChange={(e) => setDistrict(e.target.value)} />
                    <div className="grid grid-cols-2 gap-2">
                      <div>
                        <Label htmlFor="city">Cidade</Label>
                        <Input id="city" value={city} onChange={(e) => setCity(e.target.value)} />
                      </div>
                      <div>
                        <Label htmlFor="state">UF</Label>
                        <Input
                          id="state"
                          value={state}
                          onChange={(e) => setState(e.target.value.replace(/[^a-zA-Z]/g, '').toUpperCase().slice(0, 2))}
                          maxLength={2}
                        />
                      </div>
                    </div>
                  </>
                ) : null}
                <Label htmlFor="coupon">Cupom</Label>
                <Input id="coupon" value={couponCode} onChange={(e) => setCouponCode(e.target.value)} />
                <Label htmlFor="notes">Observações</Label>
                <Textarea id="notes" value={notes} onChange={(e) => setNotes(e.target.value)} />
                {!readyForPayment ? <p className="text-xs text-muted-foreground">{t('storefront.detailsRequired')}</p> : null}
                <div className="flex gap-2">
                  <Button type="button" variant="outline" onClick={() => setCheckoutStep('cart')}>{t('common.back')}</Button>
                  <Button disabled={!readyForPayment} onClick={() => setCheckoutStep('payment')}>
                    {t('storefront.continuePayment')}
                  </Button>
                </div>
              </>
            ) : null}
            {visibleStep === 'payment' ? (
              <>
                {loyalty.data && loyaltyOn && loyalty.data.points > 0 ? (
                  <div className="grid gap-1 text-sm">
                    <p>{t('storefront.loyaltyBalance', { points: loyalty.data.points, value: formatMoney(pointValue) })}</p>
                    <Label htmlFor="redeem-points">{t('storefront.redeemPoints')}</Label>
                    <Input
                      id="redeem-points"
                      type="number"
                      min={0}
                      max={loyalty.data.points}
                      value={redeemPoints || ''}
                      onChange={(e) => setRedeemPoints(Math.max(0, Number(e.target.value) || 0))}
                    />
                  </div>
                ) : null}
                <CheckoutPaymentFields
                  methods={profile?.paymentMethods ?? []}
                  total={payableTotal}
                  value={syncedPayment}
                  onChange={setPayment}
                />
                {ageNeeded ? (
                  <label htmlFor="adult-confirm" className="flex items-center gap-2 text-sm">
                    <Checkbox id="adult-confirm" checked={adult} onCheckedChange={(value) => setAdult(value === true)} />
                    Confirmo ser maior de 18 anos
                  </label>
                ) : null}
                {quote.data ? (
                  <p className="text-sm">
                    Total {formatMoney(payableTotal)}
                    {Number(quote.data.deliveryFee) > 0 ? ` · entrega ${formatMoney(quote.data.deliveryFee)}` : ''}
                    {loyaltyOn && redeemPoints > 0 ? ` (−${formatMoney(redeemPoints * pointValue)})` : ''}
                    {quote.data.zoneName ? ` · ${quote.data.zoneName}` : ''}
                  </p>
                ) : null}
                {quote.isError ? <p className="text-sm text-destructive">{ApiError.from(quote.error).message}</p> : null}
                <div className="flex gap-2">
                  <Button type="button" variant="outline" onClick={() => setCheckoutStep('details')}>{t('common.back')}</Button>
                  <Button
                    disabled={checkout.isPending || cart.length === 0 || !store.data?.open || !quote.isSuccess || quote.isFetching}
                    onClick={() => checkout.mutate()}
                  >
                    Confirmar pedido
                  </Button>
                </div>
              </>
            ) : null}
            <Button asChild variant="outline" size="sm">
              <Link to={`/loja/${slug}/pedido`}>
                <Search aria-hidden="true" />
                {t('storefront.alreadyOrdered')} {t('storefront.trackCta')}
              </Link>
            </Button>
          </CardContent>
        </Card>
      </div>
      {canOrder && selected && item.data ? (
        <ItemDialog
          detail={item.data}
          onClose={() => setSelected(null)}
          onAdd={(line) => {
            if (!canOrder) return
            setCart((current) => mergeLine(current, line))
            setSelected(null)
          }}
        />
      ) : null}
      </div>
      <StorefrontFooter store={profile} />
    </div>
  )
}

function ItemDialog({
  detail,
  onClose,
  onAdd,
}: {
  detail: PublicItem
  onClose: () => void
  onAdd: (line: CartLine) => void
}) {
  const [addonIds, setAddonIds] = React.useState<string[]>([])
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-black/40 p-4 sm:items-center">
      <Card className="w-full max-w-md">
        <CardHeader>
          <CardTitle>{detail.item.displayName}</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col gap-3">
          {detail.addonGroups.map((group) => (
            <fieldset key={group.id}>
              <legend className="text-sm font-medium">{group.name}</legend>
              {group.options.filter((option) => option.active).map((option) => (
                <label key={option.id} className="flex items-center gap-2 text-sm">
                  <Checkbox
                    checked={addonIds.includes(option.id)}
                    onCheckedChange={(checked) => {
                      setAddonIds((current) => checked === true
                        ? [...current, option.id]
                        : current.filter((id) => id !== option.id))
                    }}
                  />
                  {option.name} ({formatMoney(option.price)})
                </label>
              ))}
            </fieldset>
          ))}
          <div className="flex justify-end gap-2">
            <Button variant="ghost" onClick={onClose}>Cancelar</Button>
            <Button
              onClick={() => onAdd({
                variantId: detail.item.variantId,
                quantity: '1',
                addonIds,
                displayName: detail.item.displayName,
                unitPrice: String(detail.item.price),
              })}
            >
              Adicionar · {formatMoney(detail.item.price)}
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>
  )
}
