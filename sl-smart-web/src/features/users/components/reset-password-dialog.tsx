import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { KeyRound } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Form } from '@/components/ui/form'
import { TextField } from '@/components/ui/form-fields'
import { passwordProblem, reportFormError } from '@/lib/forms'
import { userKeys, usersApi, type User } from '../api/users-api'

interface ResetPasswordDialogProps {
  user: User | null
  onOpenChange: (open: boolean) => void
}

function ResetPasswordForm({ user, onDone }: { user: User; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const schema = z.object({
    newPassword: z.string().superRefine((value, ctx) => {
      const problem = passwordProblem(value)
      if (problem) ctx.addIssue({ code: 'custom', message: t(`validation.password.${problem}`) })
    }),
  })
  const form = useForm<{ newPassword: string }>({ resolver: zodResolver(schema), defaultValues: { newPassword: '' } })

  const reset = useMutation({
    mutationFn: (values: { newPassword: string }) => usersApi.resetPassword(user.id, values.newPassword),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: userKeys.all })
      toast.success(t('users.passwordReset'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, ['newPassword']),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => reset.mutate(values))} className="grid gap-4">
        <TextField
          name="newPassword"
          label={t('users.provisionalPassword')}
          type="password"
          autoComplete="new-password"
          description={t('users.provisionalPasswordHint')}
         
        />
        <DialogFooter>
          <Button type="button" variant="outline" onClick={onDone} disabled={reset.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={reset.isPending}>
            <KeyRound aria-hidden="true" />
            {t('users.resetPassword')}
          </Button>
        </DialogFooter>
      </form>
    </Form>
  )
}

export function ResetPasswordDialog({ user, onOpenChange }: ResetPasswordDialogProps) {
  const { t } = useTranslation()
  return (
    <Dialog open={user !== null} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{t('users.resetPasswordTitle')}</DialogTitle>
          <DialogDescription>{t('users.resetPasswordDescription', { name: user?.fullName ?? '' })}</DialogDescription>
        </DialogHeader>
        {user && <ResetPasswordForm key={user.id} user={user} onDone={() => onOpenChange(false)} />}
      </DialogContent>
    </Dialog>
  )
}
