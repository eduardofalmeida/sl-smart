import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { KeyRound } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage } from '@/components/ui/form'
import { Input } from '@/components/ui/input'
import { ApiError } from '@/lib/api/api-error'
import { applyServerErrors, passwordProblem } from '@/lib/forms'
import { safeInternalPath } from '@/lib/navigation/safe-redirect'
import { useSessionStore } from '@/stores/session-store'
import { authApi, authKeys } from '../api/auth-api'
import { AuthLayout } from '../components/auth-layout'
import { useCurrentUser } from '../hooks/use-current-user'

type ChangePasswordForm = { currentPassword: string; newPassword: string; confirmation: string }
const FIELDS = ['currentPassword', 'newPassword'] as const

export function ChangePasswordPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [params] = useSearchParams()
  const setAccessToken = useSessionStore((state) => state.setAccessToken)
  const { data: user } = useCurrentUser()
  const forced = user?.passwordChangeRequired ?? false
  const redirect = safeInternalPath(params.get('redirect'))

  const schema = z
    .object({
      currentPassword: z.string().min(1, t('validation.required')),
      newPassword: z.string().superRefine((value, ctx) => {
        const problem = passwordProblem(value)
        if (problem) ctx.addIssue({ code: 'custom', message: t(`validation.password.${problem}`) })
      }),
      confirmation: z.string(),
    })
    .refine((values) => values.newPassword === values.confirmation, {
      path: ['confirmation'],
      message: t('validation.passwordMismatch'),
    })
  const form = useForm<ChangePasswordForm>({
    resolver: zodResolver(schema),
    defaultValues: { currentPassword: '', newPassword: '', confirmation: '' },
  })

  const change = useMutation({
    mutationFn: (values: ChangePasswordForm) => authApi.changePassword(values.currentPassword, values.newPassword),
    onSuccess: async (session) => {
      setAccessToken(session.accessToken)
      await queryClient.invalidateQueries({ queryKey: authKeys.me })
      toast.success(t('auth.passwordChanged'))
      navigate(redirect, { replace: true })
    },
    onError: (error) => applyServerErrors(error, form.setError, FIELDS),
  })

  const unmappedError = change.isError && ApiError.from(change.error).details.every((d) => !d.field)

  return (
    <AuthLayout
      title={t('auth.changePasswordTitle')}
      description={forced ? t('auth.changePasswordForced') : t('auth.changePasswordDescription')}
    >
      <Form {...form}>
        <form noValidate onSubmit={form.handleSubmit((values) => change.mutate(values))} className="grid gap-4">
          {unmappedError && <Alert variant="destructive">{ApiError.from(change.error).message}</Alert>}
          <FormField
            control={form.control}
            name="currentPassword"
            render={({ field }) => (
              <FormItem>
                <FormLabel>{t('auth.currentPassword')}</FormLabel>
                <FormControl>
                  <Input type="password" autoComplete="current-password" {...field} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={form.control}
            name="newPassword"
            render={({ field }) => (
              <FormItem>
                <FormLabel>{t('auth.newPassword')}</FormLabel>
                <FormControl>
                  <Input type="password" autoComplete="new-password" {...field} />
                </FormControl>
                <FormDescription>{t('auth.passwordRules')}</FormDescription>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={form.control}
            name="confirmation"
            render={({ field }) => (
              <FormItem>
                <FormLabel>{t('auth.confirmPassword')}</FormLabel>
                <FormControl>
                  <Input type="password" autoComplete="new-password" {...field} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <Button type="submit" size="lg" loading={change.isPending}>
            <KeyRound aria-hidden="true" />
            {t('auth.savePassword')}
          </Button>
          {!forced && (
            <Button asChild variant="ghost">
              <Link to={redirect}>{t('common.cancel')}</Link>
            </Button>
          )}
        </form>
      </Form>
    </AuthLayout>
  )
}
