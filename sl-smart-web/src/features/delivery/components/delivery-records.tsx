import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input, MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { NativeSelect } from '@/components/ui/native-select'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { formatMoney, maskDecimal, maskPhone, moneyInput, parseDecimal } from '@/lib/format'
import {
  deliveryApi,
  deliveryKeys,
  type Coupon,
  type CouponKind,
  type Courier,
  type DeliveryZone,
} from '../api/delivery-api'

function toLocalInput(iso?: string): string {
  if (!iso) return ''
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return ''
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function fromLocalInput(value: string): string | undefined {
  if (!value) return undefined
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return undefined
  return date.toISOString()
}

function RecordDialog({
  open,
  title,
  saving,
  onOpenChange,
  onSave,
  children,
}: {
  open: boolean
  title: string
  saving: boolean
  onOpenChange: (open: boolean) => void
  onSave: () => void
  children: React.ReactNode
}) {
  const { t } = useTranslation()
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent aria-describedby={undefined}>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
        </DialogHeader>
        <div className="grid gap-3">{children}</div>
        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
            {t('common.cancel')}
          </Button>
          <Button type="button" loading={saving} onClick={onSave}>
            {t('common.save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function Field({ id, label, children }: { id: string; label: string; children: React.ReactNode }) {
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
    </div>
  )
}

export function ZonePanel() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: deliveryKeys.zones, queryFn: deliveryApi.zones })
  const [editing, setEditing] = React.useState<DeliveryZone | null | undefined>(undefined)
  const [removing, setRemoving] = React.useState<DeliveryZone | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: deliveryKeys.zones })

  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between">
        <CardTitle>{t('delivery.zonesTitle')}</CardTitle>
        <Button size="sm" onClick={() => setEditing(null)}>{t('delivery.add')}</Button>
      </CardHeader>
      <CardContent>
        {query.isError ? <QueryError error={query.error} onRetry={() => void query.refetch()} /> : null}
        {(query.data ?? []).length === 0 && !query.isError ? (
          <p className="text-sm text-muted-foreground">{t('delivery.emptyList')}</p>
        ) : (
          <ul className="grid gap-2">
            {(query.data ?? []).map((zone) => (
              <li key={zone.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
                <div className="min-w-0">
                  <p className="font-medium">{zone.name}</p>
                  <p className="text-xs text-muted-foreground">
                    {zone.postalPrefixes} · {formatMoney(zone.fee)} · {zone.etaMinutes} min
                    {Number(zone.minOrderAmount) > 0 ? ` · ${t('delivery.minOrder')} ${formatMoney(zone.minOrderAmount)}` : ''}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant={zone.active ? 'success' : 'secondary'}>
                    {zone.active ? t('common.active') : t('common.inactive')}
                  </Badge>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.edit')} ${zone.name}`} onClick={() => setEditing(zone)}>
                    {t('common.edit')}
                  </Button>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.delete')} ${zone.name}`} onClick={() => setRemoving(zone)}>
                    {t('common.delete')}
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
      {editing !== undefined ? (
        <ZoneForm
          key={editing?.id ?? 'new'}
          zone={editing}
          onOpenChange={(open) => { if (!open) setEditing(undefined) }}
          onSaved={async () => { setEditing(undefined); await refresh() }}
        />
      ) : null}
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => { if (!open) setRemoving(null) }}
        title={t('delivery.deleteTitle', { name: removing?.name ?? '' })}
        description={t('delivery.deleteDescription')}
        confirmLabel={t('common.delete')}
        destructive
        onConfirm={async () => {
          if (!removing) return
          await deliveryApi.deleteZone(removing.id)
          toast.success(t('delivery.zoneDeleted'))
          setRemoving(null)
          await refresh()
        }}
      />
    </Card>
  )
}

function ZoneForm({
  zone,
  onOpenChange,
  onSaved,
}: {
  zone: DeliveryZone | null
  onOpenChange: (open: boolean) => void
  onSaved: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [name, setName] = React.useState(zone?.name ?? '')
  const [prefixes, setPrefixes] = React.useState(zone?.postalPrefixes ?? '')
  const [fee, setFee] = React.useState(moneyInput(zone?.fee ?? '0'))
  const [minOrder, setMinOrder] = React.useState(moneyInput(zone?.minOrderAmount ?? '0'))
  const [eta, setEta] = React.useState(String(zone?.etaMinutes ?? 40))
  const [sortOrder, setSortOrder] = React.useState(String(zone?.sortOrder ?? 0))
  const [active, setActive] = React.useState(zone?.active ?? true)

  const save = useMutation({
    mutationFn: () => {
      const body = {
        name: name.trim(),
        postalPrefixes: prefixes.trim(),
        fee: parseDecimal(fee) ?? '0',
        minOrderAmount: parseDecimal(minOrder) ?? '0',
        etaMinutes: Number(eta) || 0,
        sortOrder: Number(sortOrder) || 0,
        active,
        version: zone?.version ?? 0,
      }
      return zone ? deliveryApi.updateZone(zone.id, body) : deliveryApi.createZone(body)
    },
    onSuccess: async () => {
      toast.success(zone ? t('delivery.zoneUpdated') : t('delivery.zoneCreated'))
      await onSaved()
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <RecordDialog
      open
      title={zone ? t('delivery.editZone') : t('delivery.newZone')}
      saving={save.isPending}
      onOpenChange={onOpenChange}
      onSave={() => { if (name.trim() && prefixes.trim()) save.mutate() }}
    >
      <Field id="zone-name" label={t('delivery.zoneName')}>
        <Input id="zone-name" value={name} onChange={(event) => setName(event.target.value)} />
      </Field>
      <Field id="zone-prefixes" label={t('delivery.prefixes')}>
        <Input id="zone-prefixes" value={prefixes} placeholder="01310, 04000" onChange={(event) => setPrefixes(event.target.value)} />
      </Field>
      <Field id="zone-fee" label={t('delivery.zoneFee')}>
        <MoneyInput id="zone-fee" value={maskDecimal(fee, 2)} onChange={(event) => setFee(maskDecimal(event.target.value, 2))} />
      </Field>
      <Field id="zone-min" label={t('delivery.minOrder')}>
        <MoneyInput id="zone-min" value={maskDecimal(minOrder, 2)} onChange={(event) => setMinOrder(maskDecimal(event.target.value, 2))} />
      </Field>
      <Field id="zone-eta" label={t('delivery.zoneEta')}>
        <Input id="zone-eta" inputMode="numeric" value={eta} onChange={(event) => setEta(event.target.value.replace(/\D/g, ''))} />
      </Field>
      <Field id="zone-order" label={t('delivery.zoneOrder')}>
        <Input id="zone-order" inputMode="numeric" value={sortOrder} onChange={(event) => setSortOrder(event.target.value.replace(/\D/g, ''))} />
      </Field>
      <ActiveField id="zone-active" checked={active} onChange={setActive} />
    </RecordDialog>
  )
}

export function CourierPanel() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: deliveryKeys.couriers, queryFn: deliveryApi.couriers })
  const [editing, setEditing] = React.useState<Courier | null | undefined>(undefined)
  const [removing, setRemoving] = React.useState<Courier | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: deliveryKeys.couriers })

  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between">
        <CardTitle>{t('delivery.couriersTitle')}</CardTitle>
        <Button size="sm" onClick={() => setEditing(null)}>{t('delivery.add')}</Button>
      </CardHeader>
      <CardContent>
        {query.isError ? <QueryError error={query.error} onRetry={() => void query.refetch()} /> : null}
        {(query.data ?? []).length === 0 && !query.isError ? (
          <p className="text-sm text-muted-foreground">{t('delivery.emptyList')}</p>
        ) : (
          <ul className="grid gap-2">
            {(query.data ?? []).map((courier) => (
              <li key={courier.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
                <div>
                  <p className="font-medium">{courier.name}</p>
                  <p className="text-xs text-muted-foreground">{courier.phone ? maskPhone(courier.phone) : t('delivery.noPhone')}</p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant={courier.active ? 'success' : 'secondary'}>
                    {courier.active ? t('common.active') : t('common.inactive')}
                  </Badge>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.edit')} ${courier.name}`} onClick={() => setEditing(courier)}>
                    {t('common.edit')}
                  </Button>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.delete')} ${courier.name}`} onClick={() => setRemoving(courier)}>
                    {t('common.delete')}
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
      {editing !== undefined ? (
        <CourierForm
          key={editing?.id ?? 'new'}
          courier={editing}
          onOpenChange={(open) => { if (!open) setEditing(undefined) }}
          onSaved={async () => { setEditing(undefined); await refresh() }}
        />
      ) : null}
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => { if (!open) setRemoving(null) }}
        title={t('delivery.deleteTitle', { name: removing?.name ?? '' })}
        description={t('delivery.deleteDescription')}
        confirmLabel={t('common.delete')}
        destructive
        onConfirm={async () => {
          if (!removing) return
          await deliveryApi.deleteCourier(removing.id)
          toast.success(t('delivery.courierDeleted'))
          setRemoving(null)
          await refresh()
        }}
      />
    </Card>
  )
}

function CourierForm({
  courier,
  onOpenChange,
  onSaved,
}: {
  courier: Courier | null
  onOpenChange: (open: boolean) => void
  onSaved: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [name, setName] = React.useState(courier?.name ?? '')
  const [phone, setPhone] = React.useState(maskPhone(courier?.phone ?? ''))
  const [active, setActive] = React.useState(courier?.active ?? true)
  const save = useMutation({
    mutationFn: () => {
      const digits = phone.replace(/\D/g, '')
      const normalized = phone.trim().startsWith('+') && digits ? `+${digits}` : digits
      const body = { name: name.trim(), phone: normalized || undefined, active, version: courier?.version ?? 0 }
      return courier
        ? deliveryApi.updateCourier(courier.id, { ...body, id: courier.id, phone: body.phone })
        : deliveryApi.createCourier(body)
    },
    onSuccess: async () => {
      toast.success(courier ? t('delivery.courierUpdated') : t('delivery.courierCreated'))
      await onSaved()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <RecordDialog
      open
      title={courier ? t('delivery.editCourier') : t('delivery.newCourier')}
      saving={save.isPending}
      onOpenChange={onOpenChange}
      onSave={() => { if (name.trim()) save.mutate() }}
    >
      <Field id="courier-name" label={t('delivery.zoneName')}>
        <Input id="courier-name" value={name} onChange={(event) => setName(event.target.value)} />
      </Field>
      <Field id="courier-phone" label={t('delivery.courierPhone')}>
        <Input id="courier-phone" inputMode="tel" value={phone} onChange={(event) => setPhone(maskPhone(event.target.value))} />
      </Field>
      <ActiveField id="courier-active" checked={active} onChange={setActive} />
    </RecordDialog>
  )
}

export function CouponPanel() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: deliveryKeys.coupons, queryFn: deliveryApi.coupons })
  const [editing, setEditing] = React.useState<Coupon | null | undefined>(undefined)
  const [removing, setRemoving] = React.useState<Coupon | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: deliveryKeys.coupons })

  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between">
        <CardTitle>{t('delivery.couponsTitle')}</CardTitle>
        <Button size="sm" onClick={() => setEditing(null)}>{t('delivery.add')}</Button>
      </CardHeader>
      <CardContent>
        {query.isError ? <QueryError error={query.error} onRetry={() => void query.refetch()} /> : null}
        {(query.data ?? []).length === 0 && !query.isError ? (
          <p className="text-sm text-muted-foreground">{t('delivery.emptyList')}</p>
        ) : (
          <ul className="grid gap-2">
            {(query.data ?? []).map((coupon) => (
              <li key={coupon.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
                <div>
                  <p className="font-medium">{coupon.code}</p>
                  <p className="text-xs text-muted-foreground">
                    {coupon.kind === 'PERCENT' ? `${coupon.amount}%` : formatMoney(coupon.amount)}
                    {Number(coupon.minOrder) > 0 ? ` · ${t('delivery.minOrder')} ${formatMoney(coupon.minOrder)}` : ''}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant={coupon.active ? 'success' : 'secondary'}>
                    {coupon.active ? t('common.active') : t('common.inactive')}
                  </Badge>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.edit')} ${coupon.code}`} onClick={() => setEditing(coupon)}>
                    {t('common.edit')}
                  </Button>
                  <Button type="button" size="sm" variant="outline" aria-label={`${t('common.delete')} ${coupon.code}`} onClick={() => setRemoving(coupon)}>
                    {t('common.delete')}
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
      {editing !== undefined ? (
        <CouponForm
          key={editing?.id ?? 'new'}
          coupon={editing}
          onOpenChange={(open) => { if (!open) setEditing(undefined) }}
          onSaved={async () => { setEditing(undefined); await refresh() }}
        />
      ) : null}
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => { if (!open) setRemoving(null) }}
        title={t('delivery.deleteTitle', { name: removing?.code ?? '' })}
        description={t('delivery.deleteDescription')}
        confirmLabel={t('common.delete')}
        destructive
        onConfirm={async () => {
          if (!removing) return
          await deliveryApi.deleteCoupon(removing.id)
          toast.success(t('delivery.couponDeleted'))
          setRemoving(null)
          await refresh()
        }}
      />
    </Card>
  )
}

function CouponForm({
  coupon,
  onOpenChange,
  onSaved,
}: {
  coupon: Coupon | null
  onOpenChange: (open: boolean) => void
  onSaved: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [code, setCode] = React.useState(coupon?.code ?? '')
  const [kind, setKind] = React.useState<CouponKind>(coupon?.kind ?? 'PERCENT')
  const [amount, setAmount] = React.useState(moneyInput(coupon?.amount ?? '10'))
  const [minOrder, setMinOrder] = React.useState(moneyInput(coupon?.minOrder ?? '0'))
  const [startsAt, setStartsAt] = React.useState(toLocalInput(coupon?.startsAt))
  const [endsAt, setEndsAt] = React.useState(toLocalInput(coupon?.endsAt))
  const [active, setActive] = React.useState(coupon?.active ?? true)
  const save = useMutation({
    mutationFn: () => {
      const body = {
        code: code.trim(),
        kind,
        amount: parseDecimal(amount) ?? '0',
        minOrder: parseDecimal(minOrder) ?? '0',
        active,
        startsAt: fromLocalInput(startsAt),
        endsAt: fromLocalInput(endsAt),
        version: coupon?.version ?? 0,
      }
      return coupon ? deliveryApi.updateCoupon(coupon.id, { ...body, id: coupon.id }) : deliveryApi.createCoupon(body)
    },
    onSuccess: async () => {
      toast.success(coupon ? t('delivery.couponUpdated') : t('delivery.couponCreated'))
      await onSaved()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <RecordDialog
      open
      title={coupon ? t('delivery.editCoupon') : t('delivery.newCoupon')}
      saving={save.isPending}
      onOpenChange={onOpenChange}
      onSave={() => { if (code.trim() && parseDecimal(amount)) save.mutate() }}
    >
      <Field id="coupon-code" label={t('delivery.couponCode')}>
        <Input id="coupon-code" value={code} onChange={(event) => setCode(event.target.value.toUpperCase())} />
      </Field>
      <Field id="coupon-kind" label={t('delivery.couponKind')}>
        <NativeSelect id="coupon-kind" value={kind} onChange={(event) => setKind(event.target.value as CouponKind)}>
          <option value="PERCENT">{t('delivery.couponPercentKind')}</option>
          <option value="FIXED">{t('delivery.couponFixedKind')}</option>
        </NativeSelect>
      </Field>
      <Field id="coupon-amount" label={kind === 'PERCENT' ? t('delivery.couponPercent') : t('delivery.couponAmount')}>
        {kind === 'PERCENT' ? (
          <Input id="coupon-amount" inputMode="decimal" value={maskDecimal(amount, 2)} onChange={(event) => setAmount(maskDecimal(event.target.value, 2))} />
        ) : (
          <MoneyInput id="coupon-amount" value={maskDecimal(amount, 2)} onChange={(event) => setAmount(maskDecimal(event.target.value, 2))} />
        )}
      </Field>
      <Field id="coupon-min" label={t('delivery.couponMin')}>
        <MoneyInput id="coupon-min" value={maskDecimal(minOrder, 2)} onChange={(event) => setMinOrder(maskDecimal(event.target.value, 2))} />
      </Field>
      <Field id="coupon-start" label={t('delivery.couponStarts')}>
        <Input id="coupon-start" type="datetime-local" value={startsAt} onChange={(event) => setStartsAt(event.target.value)} />
      </Field>
      <Field id="coupon-end" label={t('delivery.couponEnds')}>
        <Input id="coupon-end" type="datetime-local" value={endsAt} onChange={(event) => setEndsAt(event.target.value)} />
      </Field>
      <ActiveField id="coupon-active" checked={active} onChange={setActive} />
    </RecordDialog>
  )
}

function ActiveField({ id, checked, onChange }: { id: string; checked: boolean; onChange: (value: boolean) => void }) {
  const { t } = useTranslation()
  return (
    <div className="grid gap-1">
      <label htmlFor={id} className="flex h-10 items-center gap-2 text-sm">
        <Checkbox id={id} checked={checked} onCheckedChange={(value) => onChange(value === true)} />
        {t('common.active')}
      </label>
      <p className="text-xs text-muted-foreground">{t('delivery.inactiveHint')}</p>
    </div>
  )
}
