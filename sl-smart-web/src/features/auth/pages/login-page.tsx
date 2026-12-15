import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { LogIn } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { z } from 'zod'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Form, FormControl, FormField, FormItem, FormLabel, FormMessage } from '@/components/ui/form'
import { Input } from '@/components/ui/input'
import { ApiError } from '@/lib/api/api-error'
import { EMAIL_PATTERN } from '@/lib/forms'
import { safeInternalPath } from '@/lib/navigation/safe-redirect'
import { useSessionStore } from '@/stores/session-store'
import { authApi, authKeys } from '../api/auth-api'
import { AuthLayout } from '../components/auth-layout'
import { CHANGE_PASSWORD_PATH, withRedirect } from '../paths'

type LoginForm = { email: string; password: string }

export function LoginPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [params] = useSearchParams()
  const hasSession = useSessionStore((state) => state.hasSession)
  const startSession = useSessionStore((state) => state.startSession)
  const redirect = safeInternalPath(params.get('redirect'))

  const schema = z.object({
    email: z.string().trim().regex(EMAIL_PATTERN, t('validation.email')),
    password: z.string().min(1, t('validation.required')),
  })
  const form = useForm<LoginForm>({ resolver: zodResolver(schema), defaultValues: { email: '', password: '' } })

  const login = useMutation({
    mutationFn: (values: LoginForm) => authApi.login(values.email.trim(), values.password),
    onSuccess: (session) => {
      queryClient.removeQueries({ queryKey: authKeys.me })
      startSession(session.accessToken)
      if (session.passwordChangeRequired) {
        navigate(withRedirect(CHANGE_PASSWORD_PATH, redirect), { replace: true })
      } else {
        navigate(redirect, { replace: true })
      }
    },
    onError: () => form.resetField('password'),
  })

  if (hasSession && !login.isPending && !login.isSuccess) {
    return <Navigate to={redirect} replace />
  }

  return (
    <AuthLayout title={t('auth.loginTitle')} description={t('auth.loginDescription')}>
      <Form {...form}>
        <form noValidate onSubmit={form.handleSubmit((values) => login.mutate(values))} className="grid gap-4">
          {login.isError && <Alert variant="destructive">{loginErrorMessage(login.error, t)}</Alert>}
          <FormField
            control={form.control}
            name="email"
            render={({ field }) => (
              <FormItem>
                <FormLabel>{t('auth.email')}</FormLabel>
                <FormControl>
                  <Input type="email" autoComplete="username" inputMode="email" {...field} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <FormField
            control={form.control}
            name="password"
            render={({ field }) => (
              <FormItem>
                <FormLabel>{t('auth.password')}</FormLabel>
                <FormControl>
                  <Input type="password" autoComplete="current-password" {...field} />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />
          <Button type="submit" size="lg" loading={login.isPending}>
            <LogIn aria-hidden="true" />
            {t('auth.signIn')}
          </Button>
        </form>
      </Form>
    </AuthLayout>
  )
}

function loginErrorMessage(error: unknown, t: (key: string) => string): string {
  const apiError = ApiError.from(error)
  if (apiError.status === 429) return t('auth.tooManyAttempts')
  return apiError.message
}
