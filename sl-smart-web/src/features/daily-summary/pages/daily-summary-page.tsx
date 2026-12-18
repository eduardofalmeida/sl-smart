import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Pencil, Plus, Save, Send, Trash2 } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Form } from '@/components/ui/form'
import { CheckboxField, TextField } from '@/components/ui/form-fields'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { formatDateTime, maskPhone } from '@/lib/format'
import { reportFormError } from '@/lib/forms'
import { toastApiError } from '@/lib/toast-api-error'
import {
  DAILY_SUMMARY_MODELS,
  dailySummaryApi,
  dailySummaryKeys,
  type DailySummaryModel,
  type DailySummaryRecipient,
} from '../api/daily-summary-api'

interface RecipientForm {
  name: string
  phone: string
  FINANCIAL: boolean
  STOCK: boolean
  OPERATIONS: boolean
  active: boolean
  consent: boolean
}

const FIELDS = ['name', 'phone', 'consent', 'FINANCIAL'] as const

function digits(value: string) {
  return value.replace(/\D/g, '').replace(/^55(?=\d{10,11}$)/, '')
}

function RecipientFormContent({ recipient, onDone }: { recipient?: DailySummaryRecipient; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z
    .object({
      name: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
      phone: z.string().refine((value) => /^\d{10,11}$/.test(digits(value)), t('dailySummary.phoneInvalid')),
      FINANCIAL: z.boolean(),
      STOCK: z.boolean(),
      OPERATIONS: z.boolean(),
      active: z.boolean(),
      consent: z.boolean(),
    })
    .refine((values) => values.FINANCIAL || values.STOCK || values.OPERATIONS, {
      message: t('dailySummary.modelsRequired'),
      path: ['FINANCIAL'],
    })
    .refine(
      (values) => values.consent || (recipient !== undefined && digits(values.phone) === digits(recipient.phone)),
      { message: t('dailySummary.consentRequired'), path: ['consent'] },
    )
  const form = useForm<RecipientForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: recipient?.name ?? '',
      phone: recipient ? maskPhone(recipient.phone) : '',
      FINANCIAL: recipient ? recipient.models.includes('FINANCIAL') : true,
      STOCK: recipient?.models.includes('STOCK') ?? false,
      OPERATIONS: recipient?.models.includes('OPERATIONS') ?? false,
      active: recipient?.active ?? true,
      consent: false,
    },
  })
  const phoneChanged = !recipient || digits(form.watch('phone')) !== digits(recipient.phone)
  const save = useMutation({
    mutationFn: (values: RecipientForm) => {
      const payload = {
        name: values.name.trim(),
        phone: digits(values.phone),
        models: DAILY_SUMMARY_MODELS.filter((model) => values[model]),
        active: values.active,
        consent: values.consent || undefined,
      }
      return recipient ? dailySummaryApi.updateRecipient(recipient.id, payload) : dailySummaryApi.createRecipient(payload)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: dailySummaryKeys.recipients })
      toast.success(t('dailySummary.recipientSaved'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })
  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          <TextField name="name" label={t('common.name')} autoComplete="off" />
          <TextField name="phone" label={t('dailySummary.phone')} mask="phone" description={t('dailySummary.phoneHint')} />
          <fieldset className="grid gap-3">
            <legend className="mb-2 text-sm font-medium">{t('dailySummary.models')}</legend>
            {DAILY_SUMMARY_MODELS.map((model) => (
              <CheckboxField key={model} name={model} label={t(`dailySummary.model.${model}`)} description={t(`dailySummary.modelHint.${model}`)} />
            ))}
          </fieldset>
          <CheckboxField name="active" label={t('common.active')} />
          {phoneChanged ? (
            <CheckboxField name="consent" label={t('dailySummary.consent')} description={t('dailySummary.consentHint')} />
          ) : null}
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>{t('common.cancel')}</Button>
          <Button type="submit" loading={save.isPending}>
            <Save aria-hidden="true" />
            {t('common.save')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

function ModelBadges({ models }: { models: DailySummaryModel[] }) {
  const { t } = useTranslation()
  return (
    <div className="flex flex-wrap gap-1">
      {models.map((model) => <Badge key={model} variant="outline">{t(`dailySummary.model.${model}`)}</Badge>)}
    </div>
  )
}

/** Destinatários, prévia e envio do resumo do fechamento do dia (D-128). */
export function DailySummaryPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const dateId = React.useId()
  const [date, setDate] = React.useState('')
  const [editing, setEditing] = React.useState<{ recipient?: DailySummaryRecipient } | null>(null)
  const [removing, setRemoving] = React.useState<DailySummaryRecipient | null>(null)
  const [confirmSend, setConfirmSend] = React.useState(false)
  const recipients = useQuery({ queryKey: dailySummaryKeys.recipients, queryFn: dailySummaryApi.recipients })
  const preview = useQuery({ queryKey: dailySummaryKeys.preview(date), queryFn: () => dailySummaryApi.preview(date || undefined) })
  const dispatches = useQuery({ queryKey: dailySummaryKeys.dispatches, queryFn: dailySummaryApi.dispatches })
  const send = useMutation({
    mutationFn: () => dailySummaryApi.send(date || undefined),
    onSuccess: async (result) => {
      await queryClient.invalidateQueries({ queryKey: dailySummaryKeys.dispatches })
      toast.success(t('dailySummary.sent', { count: result.messages, names: result.recipients.join(', ') }))
    },
    onError: (error) => toastApiError(error),
  })
  const remove = async (recipient: DailySummaryRecipient) => {
    await dailySummaryApi.deleteRecipient(recipient.id)
    await queryClient.invalidateQueries({ queryKey: dailySummaryKeys.recipients })
    toast.success(t('dailySummary.recipientRemoved'))
  }
  const active = (recipients.data ?? []).filter((recipient) => recipient.active)

  const actions = (recipient: DailySummaryRecipient) => (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: recipient.name })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={() => setEditing({ recipient })}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => setRemoving(recipient)}>
          <Trash2 aria-hidden="true" />
          {t('common.remove')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )

  const columns: ColumnDef<DailySummaryRecipient, unknown>[] = [
    { header: t('common.name'), accessorKey: 'name', cell: ({ row }) => <span className="font-medium">{row.original.name}</span> },
    { header: t('dailySummary.phone'), cell: ({ row }) => maskPhone(row.original.phone) },
    { header: t('dailySummary.models'), cell: ({ row }) => <ModelBadges models={row.original.models} /> },
    {
      header: t('common.status'),
      cell: ({ row }) => (
        <Badge variant={row.original.active ? 'success' : 'secondary'}>
          {row.original.active ? t('common.active') : t('common.inactive')}
        </Badge>
      ),
    },
    { id: 'actions', header: () => <span className="sr-only">{t('common.actions')}</span>, cell: ({ row }) => <div className="flex justify-end">{actions(row.original)}</div> },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('dailySummary.title')}
        description={t('dailySummary.description')}
        actions={
          <>
            <Button variant="outline" onClick={() => setConfirmSend(true)} disabled={active.length === 0} loading={send.isPending}>
              <Send aria-hidden="true" />
              {t('dailySummary.sendNow')}
            </Button>
            <Button onClick={() => setEditing({})}>
              <Plus aria-hidden="true" />
              {t('dailySummary.newRecipient')}
            </Button>
          </>
        }
      />
      {recipients.isError ? (
        <QueryError error={recipients.error} onRetry={() => recipients.refetch()} retrying={recipients.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={recipients.data ?? []}
          getRowId={(recipient) => recipient.id}
          loading={recipients.isPending}
          emptyTitle={t('dailySummary.empty')}
          renderMobileCard={(recipient) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex flex-col gap-1">
                <span className="font-medium">{recipient.name}</span>
                <span className="text-xs text-muted-foreground">{maskPhone(recipient.phone)}</span>
                <ModelBadges models={recipient.models} />
              </div>
              {actions(recipient)}
            </div>
          )}
        />
      )}
      <Card>
        <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="grid gap-1">
            <CardTitle>{t('dailySummary.previewTitle')}</CardTitle>
            <CardDescription>{t('dailySummary.previewDescription')}</CardDescription>
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={dateId}>{t('dailySummary.date')}</Label>
            <Input id={dateId} type="date" value={date} onChange={(event) => setDate(event.target.value)} className="w-44" />
          </div>
        </CardHeader>
        <CardContent className="grid gap-3 md:grid-cols-3">
          {preview.isError ? <QueryError error={preview.error} onRetry={() => preview.refetch()} /> : null}
          {preview.isPending ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
          {preview.data?.messages.map((message) => (
            <article key={message.model} className="rounded-lg border bg-muted/40 p-3" aria-label={message.title}>
              <p className="text-sm whitespace-pre-wrap">{message.text}</p>
            </article>
          ))}
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>{t('dailySummary.historyTitle')}</CardTitle>
          <CardDescription>{t('dailySummary.historyDescription')}</CardDescription>
        </CardHeader>
        <CardContent>
          {dispatches.data && dispatches.data.length > 0 ? (
            <ul className="grid gap-1 text-sm">
              {dispatches.data.map((row) => (
                <li key={row.id}>
                  {formatDateTime(row.createdAt)} · {t(`dailySummary.model.${row.model}`)} · {maskPhone(row.destination)} ·{' '}
                  {t(`dailySummary.trigger.${row.trigger}`)}
                </li>
              ))}
            </ul>
          ) : (
            <p className="text-sm text-muted-foreground">{t('dailySummary.historyEmpty')}</p>
          )}
        </CardContent>
      </Card>
      <Sheet open={editing !== null} onOpenChange={(open) => !open && setEditing(null)}>
        <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
          <SheetHeader>
            <SheetTitle>{editing?.recipient ? t('dailySummary.editRecipient') : t('dailySummary.newRecipient')}</SheetTitle>
            <SheetDescription>{t('dailySummary.formDescription')}</SheetDescription>
          </SheetHeader>
          {editing ? (
            <RecipientFormContent key={editing.recipient?.id ?? 'new'} recipient={editing.recipient} onDone={() => setEditing(null)} />
          ) : null}
        </SheetContent>
      </Sheet>
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => !open && setRemoving(null)}
        title={t('dailySummary.removeTitle')}
        description={t('dailySummary.removeDescription', { name: removing?.name ?? '' })}
        destructive
        confirmLabel={t('common.remove')}
        onConfirm={() => (removing ? remove(removing) : undefined)}
      />
      <ConfirmDialog
        open={confirmSend}
        onOpenChange={setConfirmSend}
        title={t('dailySummary.sendTitle')}
        description={t('dailySummary.sendDescription', { count: active.length })}
        confirmLabel={t('dailySummary.sendNow')}
        onConfirm={() => send.mutateAsync().then(() => undefined)}
      />
    </div>
  )
}
