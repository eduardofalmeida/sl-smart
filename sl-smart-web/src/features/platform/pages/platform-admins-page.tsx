import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { Plus, Save } from 'lucide-react'
import { useState } from 'react'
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
import { Form } from '@/components/ui/form'
import { TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useCurrentUser } from '@/features/auth/hooks/use-current-user'
import { formatDateTime } from '@/lib/format'
import { EMAIL_PATTERN, reportFormError } from '@/lib/forms'
import { platformApi, platformKeys, type PlatformAdmin } from '../api/platform-api'

const FIELDS = ['fullName', 'email', 'password'] as const

interface AdminForm {
  fullName: string
  email: string
  password: string
}

export function PlatformAdminsPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const me = useCurrentUser()
  const [creating, setCreating] = useState(false)
  const [pending, setPending] = useState<PlatformAdmin | null>(null)
  const query = useQuery({ queryKey: platformKeys.admins, queryFn: platformApi.admins })

  const toggle = useMutation({
    mutationFn: (admin: PlatformAdmin) =>
      admin.active ? platformApi.deactivateAdmin(admin.id) : platformApi.activateAdmin(admin.id),
    onSuccess: (_updated, admin) => {
      toast.success(admin.active ? t('platform.adminDeactivated') : t('platform.adminActivated'))
      void queryClient.invalidateQueries({ queryKey: platformKeys.admins })
    },
  })

  const columns: ColumnDef<PlatformAdmin, unknown>[] = [
    { header: t('users.fullName'), accessorKey: 'fullName' },
    { header: t('common.email'), accessorKey: 'email' },
    {
      header: t('common.status'),
      accessorKey: 'active',
      cell: ({ row }) => (
        <div className="flex flex-wrap gap-1">
          <Badge variant={row.original.active ? 'success' : 'secondary'}>
            {row.original.active ? t('common.active') : t('common.inactive')}
          </Badge>
          {row.original.locked ? <Badge variant="destructive">{t('users.locked')}</Badge> : null}
          {row.original.mustChangePassword ? <Badge variant="warning">{t('users.pendingPasswordChange')}</Badge> : null}
        </div>
      ),
    },
    {
      header: t('users.lastLogin'),
      accessorKey: 'lastLoginAt',
      meta: { hideBelow: 'lg' },
      cell: ({ row }) => (
        <span className="tabular-nums">{formatDateTime(row.original.lastLoginAt) || t('users.neverLoggedIn')}</span>
      ),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => {
        if (row.original.id === me.data?.id) return null
        return (
          <div className="flex justify-end">
            <Button variant="outline" size="sm" type="button" onClick={() => setPending(row.original)}>
              {row.original.active ? t('common.deactivate') : t('common.activate')}
            </Button>
          </div>
        )
      },
    },
  ]

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('platform.adminsTitle')}
        description={t('platform.adminsDescription')}
        actions={
          <Button type="button" onClick={() => setCreating(true)}>
            <Plus aria-hidden="true" />
            {t('platform.newAdmin')}
          </Button>
        }
      />
      {query.isError ? (
        <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={query.data ?? []}
          getRowId={(row) => row.id}
          loading={query.isPending}
          emptyTitle={t('platform.adminsEmpty')}
        />
      )}
      <AdminCreateSheet open={creating} onOpenChange={setCreating} />
      <ConfirmDialog
        open={pending !== null}
        onOpenChange={(open) => !open && setPending(null)}
        title={pending?.active ? t('platform.deactivateAdminTitle') : t('platform.activateAdminTitle')}
        description={
          pending?.active
            ? t('platform.deactivateAdminDescription', { name: pending.fullName })
            : t('platform.activateAdminDescription', { name: pending?.fullName })
        }
        destructive={pending?.active}
        confirmLabel={pending?.active ? t('common.deactivate') : t('common.activate')}
        onConfirm={async () => {
          if (!pending) return
          await toggle.mutateAsync(pending)
        }}
      />
    </div>
  )
}

function AdminCreateSheet({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    fullName: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    email: z.string().trim().regex(EMAIL_PATTERN, t('validation.email')),
    password: z.string().min(10, t('validation.password.length')).max(128, t('validation.password.length')),
  })
  const form = useForm<AdminForm>({
    resolver: zodResolver(schema),
    defaultValues: { fullName: '', email: '', password: '' },
  })
  const create = useMutation({
    mutationFn: platformApi.createAdmin,
    onSuccess: () => {
      toast.success(t('platform.adminCreated'))
      void queryClient.invalidateQueries({ queryKey: platformKeys.admins })
      form.reset()
      onOpenChange(false)
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="lg" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{t('platform.newAdmin')}</SheetTitle>
          <SheetDescription>{t('users.provisionalPasswordHint')}</SheetDescription>
        </SheetHeader>
        <Form {...form}>
          <form className="flex min-h-0 flex-1 flex-col" noValidate onSubmit={form.handleSubmit((values) => create.mutate(values))}>
            <SheetBody className="grid gap-4 py-4">
              <TextField name="fullName" label={t('users.fullName')} autoComplete="name" />
              <TextField name="email" label={t('common.email')} type="email" autoComplete="off" />
              <TextField name="password" label={t('users.provisionalPassword')} type="password" autoComplete="new-password" />
            </SheetBody>
            <SheetFooter>
              <Button type="submit" loading={create.isPending}>
                <Save aria-hidden="true" />
                {t('common.save')}
              </Button>
            </SheetFooter>
          </form>
        </Form>
      </SheetContent>
    </Sheet>
  )
}
