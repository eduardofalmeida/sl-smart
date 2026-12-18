import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { PageHeader } from '@/components/layout/page-header'
import { EmptyState } from '@/components/feedback/empty-state'
import { QueryError } from '@/components/feedback/query-error'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { NativeSelect } from '@/components/ui/native-select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input, MoneyInput } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { formatDateTime, formatMoney, maskDecimal, parseDecimal } from '@/lib/format'
import { cashApi, posKeys, type CashSession, type PaymentKind } from '../api/pos-api'

const TABS = ['session', 'registers', 'methods', 'history'] as const
type Tab = (typeof TABS)[number]
const KINDS: PaymentKind[] = ['CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER', 'STORE_CREDIT']

export function CashPage() {
  const { t } = useTranslation()
  const { can } = useAuthorization()
  const canSettings = can(PERMISSIONS.settingsManage)
  const canWithdraw = can(PERMISSIONS.cashierWithdraw)
  const [tab, setTab] = React.useState<Tab>('session')

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={t('cash.title')} description={t('cash.description')} />
      <SegmentedControl
        label={t('cash.tabsLabel')}
        value={tab}
        onValueChange={setTab}
        options={TABS.map((item) => ({ value: item, label: t(`cash.tabs.${item}`) }))}
      />
      {tab === 'session' && <SessionPanel canWithdraw={canWithdraw} />}
      {tab === 'registers' && <RegistersPanel canManage={canSettings} />}
      {tab === 'methods' && <MethodsPanel canManage={canSettings} />}
      {tab === 'history' && <HistoryPanel />}
    </div>
  )
}

function SessionPanel({ canWithdraw }: { canWithdraw: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const session = useQuery({ queryKey: posKeys.currentSession, queryFn: cashApi.currentSession })
  const registers = useQuery({ queryKey: posKeys.registers, queryFn: cashApi.listRegisters })
  const [openOpen, setOpenOpen] = React.useState(false)
  const [closeOpen, setCloseOpen] = React.useState(false)
  const [supplyOpen, setSupplyOpen] = React.useState(false)
  const [withdrawOpen, setWithdrawOpen] = React.useState(false)

  const invalidate = async () => {
    await queryClient.invalidateQueries({ queryKey: posKeys.currentSession })
    await queryClient.invalidateQueries({ queryKey: posKeys.context })
    await queryClient.invalidateQueries({ queryKey: posKeys.sessions() })
  }

  if (session.isError) return <QueryError error={session.error} onRetry={() => void session.refetch()} />
  const current = session.data
  return (
    <div className="grid gap-4">
      {!current ? (
        <div className="rounded-lg border p-6">
          <p className="mb-3 text-sm text-muted-foreground">{t('cash.noSession')}</p>
          <Button onClick={() => setOpenOpen(true)}>{t('cash.open')}</Button>
        </div>
      ) : (
        <div className="grid gap-4 rounded-lg border p-6">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-lg font-semibold">{current.registerName}</p>
              <p className="text-sm text-muted-foreground">{t('cash.openedAt')}: {formatDateTime(current.openedAt)}</p>
            </div>
            <Badge variant={current.status === 'OPEN' ? 'success' : 'secondary'}>{t(`cash.statuses.${current.status}`)}</Badge>
          </div>
          <p>{t('cash.openingFund')}: {formatMoney(current.openingFund)}</p>
          {Number(current.serviceFeeTotal ?? 0) > 0 ? (
            <p>{t('cash.serviceFeeTotal')}: {formatMoney(current.serviceFeeTotal)}</p>
          ) : null}
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" onClick={() => setSupplyOpen(true)}>{t('cash.supply')}</Button>
            {canWithdraw && <Button variant="outline" onClick={() => setWithdrawOpen(true)}>{t('cash.withdraw')}</Button>}
            <Button onClick={() => setCloseOpen(true)}>{t('cash.close')}</Button>
          </div>
          <ul className="grid gap-1 text-sm">
            {current.movements.map((movement) => (
              <li key={movement.id} className="flex justify-between">
                <span>{t(`cash.movementTypes.${movement.type}`)}</span>
                <span>{formatMoney(movement.amount)}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
      <OpenDialog open={openOpen} onOpenChange={setOpenOpen} registers={registers.data ?? []} onDone={invalidate} />
      {current && (
        <>
          <AmountDialog open={supplyOpen} onOpenChange={setSupplyOpen} title={t('cash.supplyTitle')} onSubmit={(amount, notes) => cashApi.supply(current.id, amount, notes)} success={t('cash.supplied')} onDone={invalidate} />
          <AmountDialog open={withdrawOpen} onOpenChange={setWithdrawOpen} title={t('cash.withdrawTitle')} pin onSubmit={(amount, notes, pin) => cashApi.withdraw(current.id, amount, notes, pin)} success={t('cash.withdrawn')} onDone={invalidate} />
          <CloseDialog open={closeOpen} onOpenChange={setCloseOpen} session={current} onDone={invalidate} />
        </>
      )}
    </div>
  )
}

function OpenDialog({ open, onOpenChange, registers, onDone }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  registers: Array<{ id: string; name: string; active: boolean }>
  onDone: () => Promise<void>
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent aria-describedby={undefined}>
        {open && <OpenForm registers={registers} onClose={() => onOpenChange(false)} onDone={onDone} />}
      </DialogContent>
    </Dialog>
  )
}

function OpenForm({ registers, onClose, onDone }: {
  registers: Array<{ id: string; name: string; active: boolean }>
  onClose: () => void
  onDone: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [registerId, setRegisterId] = React.useState(registers.find((item) => item.active)?.id ?? '')
  const [fund, setFund] = React.useState('0.00')
  const save = useMutation({
    mutationFn: () => cashApi.openSession(registerId, parseDecimal(fund) ?? '0'),
    onSuccess: async () => {
      toast.success(t('cash.opened'))
      onClose()
      await onDone()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <>
        <DialogHeader>
          <DialogTitle>{t('cash.openTitle')}</DialogTitle>
        </DialogHeader>
        <div className="grid gap-3">
          <Label htmlFor="cash-register">{t('cash.register')}</Label>
          <NativeSelect id="cash-register" value={registerId} onChange={(e) => setRegisterId(e.target.value)}>
            {registers.filter((item) => item.active).map((item) => (
              <option key={item.id} value={item.id}>{item.name}</option>
            ))}
          </NativeSelect>
          <Label htmlFor="cash-fund">{t('cash.openingFund')}</Label>
          <MoneyInput id="cash-fund" value={maskDecimal(fund, 2)} onChange={(e) => setFund(maskDecimal(e.target.value, 2))} />
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button disabled={!registerId || save.isPending} onClick={() => save.mutate()}>{t('cash.open')}</Button>
        </DialogFooter>
    </>
  )
}

function AmountDialog({ open, onOpenChange, title, pin, onSubmit, success, onDone }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  title: string
  pin?: boolean
  onSubmit: (amount: string, notes?: string, pin?: string) => Promise<unknown>
  success: string
  onDone: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [amount, setAmount] = React.useState('')
  const [notes, setNotes] = React.useState('')
  const [pinValue, setPinValue] = React.useState('')
  const save = useMutation({
    mutationFn: () => onSubmit(parseDecimal(amount) ?? '0', notes || undefined, pinValue || undefined),
    onSuccess: async () => {
      toast.success(success)
      onOpenChange(false)
      setAmount('')
      setNotes('')
      setPinValue('')
      await onDone()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent aria-describedby={undefined}>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
        </DialogHeader>
        <div className="grid gap-3">
          <Label htmlFor="cash-amount">{t('cash.amount')}</Label>
          <MoneyInput id="cash-amount" value={maskDecimal(amount, 2)} onChange={(e) => setAmount(maskDecimal(e.target.value, 2))} />
          <Label htmlFor="cash-notes">{t('cash.notes')}</Label>
          <Input id="cash-notes" value={notes} onChange={(e) => setNotes(e.target.value)} />
          {pin && (
            <>
              <Label htmlFor="cash-pin">{t('pos.pin')}</Label>
              <Input id="cash-pin" value={pinValue} onChange={(e) => setPinValue(e.target.value)} inputMode="numeric" autoComplete="off" />
            </>
          )}
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>{t('common.cancel')}</Button>
          <Button disabled={!parseDecimal(amount) || save.isPending} onClick={() => save.mutate()}>{t('common.confirm')}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function CloseDialog({ open, onOpenChange, session, onDone }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  session: CashSession
  onDone: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [counted, setCounted] = React.useState('')
  const [result, setResult] = React.useState<CashSession | null>(null)
  const save = useMutation({
    mutationFn: () => cashApi.close(session.id, parseDecimal(counted) ?? '0'),
    onSuccess: async (closed) => {
      setResult(closed)
      toast.success(t('cash.closed'))
      await onDone()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <Dialog open={open} onOpenChange={(value) => { onOpenChange(value); if (!value) setResult(null) }}>
      <DialogContent aria-describedby={undefined}>
        <DialogHeader>
          <DialogTitle>{t('cash.closeTitle')}</DialogTitle>
          <DialogDescription>{t('cash.closeDescription')}</DialogDescription>
        </DialogHeader>
        {result ? (
          <div className="grid gap-2 text-sm">
            <p>{t('cash.countedCash')}: {formatMoney(result.countedCash)}</p>
            <p>{t('cash.expectedCash')}: {formatMoney(result.expectedCash)}</p>
            <p className="font-semibold">{t('cash.difference')}: {formatMoney(result.difference)}</p>
          </div>
        ) : (
          <div className="grid gap-2">
            <Label htmlFor="cash-counted">{t('cash.countedCash')}</Label>
            <MoneyInput id="cash-counted" value={maskDecimal(counted, 2)} onChange={(e) => setCounted(maskDecimal(e.target.value, 2))} />
          </div>
        )}
        <DialogFooter>
          {result ? (
            <Button onClick={() => onOpenChange(false)}>{t('common.close')}</Button>
          ) : (
            <>
              <Button variant="outline" onClick={() => onOpenChange(false)}>{t('common.cancel')}</Button>
              <Button disabled={save.isPending} onClick={() => save.mutate()}>{t('cash.close')}</Button>
            </>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function RegistersPanel({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const registers = useQuery({ queryKey: posKeys.registers, queryFn: cashApi.listRegisters })
  const [name, setName] = React.useState('')
  const [editing, setEditing] = React.useState<{ id: string; name: string; version: number } | null>(null)
  const invalidate = () => queryClient.invalidateQueries({ queryKey: posKeys.registers })
  const save = useMutation({
    mutationFn: () => cashApi.createRegister(name.trim()),
    onSuccess: async () => {
      toast.success(t('cash.registerCreated'))
      setName('')
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  const update = useMutation({
    mutationFn: () => cashApi.updateRegister(editing!.id, editing!.name.trim(), editing!.version),
    onSuccess: async () => {
      toast.success(t('cash.registerUpdated'))
      setEditing(null)
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  const toggle = useMutation({
    mutationFn: (register: { id: string; active: boolean }) =>
      register.active ? cashApi.deactivateRegister(register.id) : cashApi.activateRegister(register.id),
    onSuccess: async (_data, register) => {
      toast.success(register.active ? t('cash.registerDeactivated') : t('cash.registerActivated'))
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  if (registers.isError) return <QueryError error={registers.error} onRetry={() => void registers.refetch()} />
  return (
    <div className="grid gap-4">
      {canManage && (
        <form className="flex flex-wrap gap-2" onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
          <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={t('cash.registerName')} aria-label={t('cash.registerName')} />
          <Button type="submit" disabled={!name.trim() || save.isPending}>{t('cash.newRegister')}</Button>
        </form>
      )}
      <ul className="grid gap-2">
        {(registers.data ?? []).map((register) => (
          <li key={register.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
            <div>
              <p className="font-medium">{register.name}</p>
              <p className="text-sm text-muted-foreground">{register.active ? t('common.active') : t('common.inactive')}</p>
            </div>
            {canManage ? (
              <div className="flex flex-wrap gap-2">
                <Button type="button" size="sm" variant="outline" onClick={() => setEditing({ id: register.id, name: register.name, version: register.version })}>
                  {t('common.edit')}
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  disabled={toggle.isPending}
                  title={register.active ? t('cash.deactivateRegisterHint') : undefined}
                  onClick={() => toggle.mutate(register)}
                >
                  {register.active ? t('common.deactivate') : t('common.activate')}
                </Button>
              </div>
            ) : null}
          </li>
        ))}
      </ul>
      {(registers.data?.length ?? 0) === 0 && <EmptyState title={t('cash.emptyRegisters')} className="py-8" />}
      <Dialog open={Boolean(editing)} onOpenChange={(open) => { if (!open) setEditing(null) }}>
        <DialogContent aria-describedby={undefined}>
          <DialogHeader>
            <DialogTitle>{t('cash.editRegister')}</DialogTitle>
          </DialogHeader>
          <div className="grid gap-2">
            <Label htmlFor="edit-register-name">{t('cash.registerName')}</Label>
            <Input
              id="edit-register-name"
              value={editing?.name ?? ''}
              onChange={(e) => setEditing((current) => current ? { ...current, name: e.target.value } : current)}
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setEditing(null)}>{t('common.cancel')}</Button>
            <Button disabled={!editing?.name.trim() || update.isPending} onClick={() => update.mutate()}>{t('common.save')}</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

function MethodsPanel({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const methods = useQuery({ queryKey: posKeys.methods, queryFn: cashApi.listMethods })
  const [name, setName] = React.useState('')
  const [kind, setKind] = React.useState<PaymentKind>('CASH')
  const [editing, setEditing] = React.useState<{
    id: string
    name: string
    kind: PaymentKind
    opensDrawer: boolean
    requiresConfirmation: boolean
    sortOrder: number
    version: number
  } | null>(null)
  const invalidate = () => queryClient.invalidateQueries({ queryKey: posKeys.methods })
  const save = useMutation({
    mutationFn: () => cashApi.createMethod({
      name: name.trim(),
      kind,
      opensDrawer: kind === 'CASH',
      requiresConfirmation: kind === 'PIX',
      sortOrder: methods.data?.length ?? 0,
    }),
    onSuccess: async () => {
      toast.success(t('cash.methodCreated'))
      setName('')
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  const update = useMutation({
    mutationFn: () => cashApi.updateMethod(editing!.id, {
      name: editing!.name.trim(),
      kind: editing!.kind,
      opensDrawer: editing!.opensDrawer,
      requiresConfirmation: editing!.requiresConfirmation,
      sortOrder: editing!.sortOrder,
      version: editing!.version,
    }),
    onSuccess: async () => {
      toast.success(t('cash.methodUpdated'))
      setEditing(null)
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  const toggle = useMutation({
    mutationFn: (method: { id: string; active: boolean }) =>
      method.active ? cashApi.deactivateMethod(method.id) : cashApi.activateMethod(method.id),
    onSuccess: async (_data, method) => {
      toast.success(method.active ? t('cash.methodDeactivated') : t('cash.methodActivated'))
      await invalidate()
    },
    onError: (error) => toastApiError(error),
  })
  if (methods.isError) return <QueryError error={methods.error} onRetry={() => void methods.refetch()} />
  return (
    <div className="grid gap-4">
      {canManage && (
        <form className="flex flex-wrap gap-2" onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
          <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={t('cash.methodName')} aria-label={t('cash.methodName')} />
          <NativeSelect className="w-44" value={kind} onChange={(e) => setKind(e.target.value as PaymentKind)} aria-label={t('cash.methodKind')}>
            {KINDS.map((item) => <option key={item} value={item}>{t(`cash.kinds.${item}`)}</option>)}
          </NativeSelect>
          <Button type="submit" disabled={!name.trim() || save.isPending}>{t('cash.newMethod')}</Button>
        </form>
      )}
      <ul className="grid gap-2">
        {(methods.data ?? []).map((method) => (
          <li key={method.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
            <div>
              <p className="font-medium">{method.name}</p>
              <p className="text-sm text-muted-foreground">
                {t(`cash.kinds.${method.kind}`)} · {method.active ? t('common.active') : t('common.inactive')}
              </p>
            </div>
            {canManage ? (
              <div className="flex flex-wrap gap-2">
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => setEditing({
                    id: method.id,
                    name: method.name,
                    kind: method.kind,
                    opensDrawer: method.opensDrawer,
                    requiresConfirmation: method.requiresConfirmation,
                    sortOrder: method.sortOrder,
                    version: method.version,
                  })}
                >
                  {t('common.edit')}
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  disabled={toggle.isPending}
                  title={method.active ? t('cash.deactivateMethodHint') : undefined}
                  onClick={() => toggle.mutate(method)}
                >
                  {method.active ? t('common.deactivate') : t('common.activate')}
                </Button>
              </div>
            ) : null}
          </li>
        ))}
      </ul>
      <Dialog open={Boolean(editing)} onOpenChange={(open) => { if (!open) setEditing(null) }}>
        <DialogContent aria-describedby={undefined}>
          <DialogHeader>
            <DialogTitle>{t('cash.editMethod')}</DialogTitle>
          </DialogHeader>
          <div className="grid gap-3">
            <div className="grid gap-2">
              <Label htmlFor="edit-method-name">{t('cash.methodName')}</Label>
              <Input
                id="edit-method-name"
                value={editing?.name ?? ''}
                onChange={(e) => setEditing((current) => current ? { ...current, name: e.target.value } : current)}
              />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="edit-method-kind">{t('cash.methodKind')}</Label>
              <NativeSelect
                id="edit-method-kind"
                value={editing?.kind ?? 'CASH'}
                onChange={(e) => setEditing((current) => current ? {
                  ...current,
                  kind: e.target.value as PaymentKind,
                  opensDrawer: e.target.value === 'CASH',
                  requiresConfirmation: e.target.value === 'PIX',
                } : current)}
              >
                {KINDS.map((item) => <option key={item} value={item}>{t(`cash.kinds.${item}`)}</option>)}
              </NativeSelect>
            </div>
            <label className="flex items-center gap-2 text-sm">
              <Checkbox
                checked={editing?.opensDrawer ?? false}
                onCheckedChange={(value) => setEditing((current) => current ? { ...current, opensDrawer: value === true } : current)}
              />
              {t('cash.opensDrawer')}
            </label>
            <label className="flex items-center gap-2 text-sm">
              <Checkbox
                checked={editing?.requiresConfirmation ?? false}
                onCheckedChange={(value) => setEditing((current) => current ? { ...current, requiresConfirmation: value === true } : current)}
              />
              {t('cash.requiresConfirmation')}
            </label>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setEditing(null)}>{t('common.cancel')}</Button>
            <Button disabled={!editing?.name.trim() || update.isPending} onClick={() => update.mutate()}>{t('common.save')}</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

function HistoryPanel() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { user } = useAuthorization()
  const canReopen = user?.roles.some((role) => role === 'OWNER' || role === 'MANAGER') ?? false
  const [reopenId, setReopenId] = React.useState<string>()
  const history = useQuery({
    queryKey: posKeys.sessions(),
    queryFn: () => cashApi.listSessions(undefined, { page: 0, size: 20 }),
  })
  if (history.isError) return <QueryError error={history.error} onRetry={() => void history.refetch()} />
  const rows = history.data?.content ?? []
  if (rows.length === 0) return <EmptyState title={t('cash.emptyHistory')} className="py-8" />
  return (
    <>
      <ul className="grid gap-2">
        {rows.map((session) => (
          <li key={session.id} className="grid gap-1 rounded-lg border p-3 text-sm">
            <div className="flex items-center justify-between gap-2">
              <span>{session.registerName} · {formatDateTime(session.openedAt)}</span>
              <span>{t(`cash.statuses.${session.status}`)}</span>
            </div>
            {session.status === 'CLOSED' && (
              <p className="text-muted-foreground">
                {t('cash.expectedCash')}: {formatMoney(session.expectedCash)} · {t('cash.difference')}: {formatMoney(session.difference)}
              </p>
            )}
            {canReopen && session.status === 'CLOSED' && (
              <Button type="button" size="sm" variant="outline" className="justify-self-start" onClick={() => setReopenId(session.id)}>
                {t('cash.reopen')}
              </Button>
            )}
          </li>
        ))}
      </ul>
      <ReopenDialog
        open={Boolean(reopenId)}
        onOpenChange={(open) => { if (!open) setReopenId(undefined) }}
        sessionId={reopenId}
        onDone={async () => {
          await queryClient.invalidateQueries({ queryKey: posKeys.sessions() })
          await queryClient.invalidateQueries({ queryKey: posKeys.currentSession })
          await queryClient.invalidateQueries({ queryKey: posKeys.context })
        }}
      />
    </>
  )
}

function ReopenDialog({ open, onOpenChange, sessionId, onDone }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  sessionId?: string
  onDone: () => Promise<void>
}) {
  const { t } = useTranslation()
  const [reason, setReason] = React.useState('')
  const save = useMutation({
    mutationFn: () => cashApi.reopen(sessionId!, reason.trim()),
    onSuccess: async () => {
      toast.success(t('cash.reopened'))
      setReason('')
      onOpenChange(false)
      await onDone()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent aria-describedby={undefined}>
        <DialogHeader>
          <DialogTitle>{t('cash.reopenTitle')}</DialogTitle>
        </DialogHeader>
        <div className="grid gap-2">
          <Label htmlFor="cash-reopen-reason">{t('cash.reopenReason')}</Label>
          <Input id="cash-reopen-reason" value={reason} onChange={(event) => setReason(event.target.value)} />
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>{t('common.cancel')}</Button>
          <Button disabled={!sessionId || !reason.trim() || save.isPending} onClick={() => save.mutate()}>{t('cash.reopen')}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
