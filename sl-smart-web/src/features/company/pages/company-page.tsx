import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { QueryError } from '@/components/feedback/query-error'
import { ADDRESS_FIELDS, addressSchema, toAddressForm, toAddressPayload, type AddressForm } from '@/components/forms/address'
import { AddressFields } from '@/components/forms/address-fields'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Form } from '@/components/ui/form'
import { SelectField, TextField } from '@/components/ui/form-fields'
import { Skeleton } from '@/components/ui/skeleton'
import { authKeys } from '@/features/auth/api/auth-api'
import { emptyToUndefined, formatCnpj } from '@/lib/format'
import { EMAIL_PATTERN, PHONE_PATTERN, reportFormError } from '@/lib/forms'
import { BRAZIL_TIMEZONES } from '@/lib/timezones'
import { companyApi, companyKeys, type Company } from '../api/company-api'
import { LoyaltyProgramCard } from '../components/loyalty-program-card'

interface CompanyForm {
  legalName: string
  tradeName: string
  email: string
  phone: string
  timezone: string
  address: AddressForm
}

const FIELDS = ['legalName', 'tradeName', 'email', 'phone', 'timezone', ...ADDRESS_FIELDS] as const

function CompanyEditor({ company }: { company: Company }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()

  const schema = z.object({
    legalName: z.string().trim().min(1, t('validation.required')).max(160, t('validation.maxLength', { count: 160 })),
    tradeName: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    email: z.string().trim().refine((v) => v === '' || EMAIL_PATTERN.test(v), t('validation.email')),
    phone: z.string().trim().regex(PHONE_PATTERN, t('validation.phone')),
    timezone: z.string().min(1, t('validation.required')),
    address: addressSchema(t),
  })

  const form = useForm<CompanyForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      legalName: company.legalName,
      tradeName: company.tradeName,
      email: company.email ?? '',
      phone: company.phone ?? '',
      timezone: company.timezone,
      address: toAddressForm(company.address),
    },
  })

  const save = useMutation({
    mutationFn: (values: CompanyForm) =>
      companyApi.update({
        legalName: values.legalName.trim(),
        tradeName: values.tradeName.trim(),
        email: emptyToUndefined(values.email),
        phone: emptyToUndefined(values.phone),
        timezone: values.timezone,
        address: toAddressPayload(values.address),
        version: company.version,
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(companyKeys.current, updated)
      void queryClient.invalidateQueries({ queryKey: authKeys.me })
      toast.success(t('company.saved'))
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))}>
        <Card>
          <CardContent className="grid gap-6 pt-6">
            <dl className="grid gap-3 sm:grid-cols-3">
              <div className="rounded-lg bg-muted/60 p-3">
                <dt className="text-xs text-muted-foreground">{t('company.document')}</dt>
                <dd className="mt-1 font-semibold tabular-nums">{formatCnpj(company.document)}</dd>
              </div>
              <div className="rounded-lg bg-muted/60 p-3">
                <dt className="text-xs text-muted-foreground">{t('company.status')}</dt>
                <dd className="mt-1">
                  <Badge variant={company.status === 'ACTIVE' ? 'success' : 'warning'}>
                    {t(`company.statuses.${company.status}`)}
                  </Badge>
                </dd>
              </div>
              <div className="rounded-lg bg-muted/60 p-3">
                <dt className="text-xs text-muted-foreground">{t('company.currency')}</dt>
                <dd className="mt-1 font-semibold">{company.currency}</dd>
              </div>
            </dl>
            <div className="grid gap-4 sm:grid-cols-2">
              <TextField name="legalName" label={t('company.legalName')} autoComplete="organization" />
              <TextField name="tradeName" label={t('company.tradeName')} />
              <TextField name="email" label={t('common.email')} type="email" autoComplete="email" />
              <TextField name="phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="tel" />
              <SelectField
                name="timezone"
                label={t('common.timezone')}
                options={BRAZIL_TIMEZONES}
                description={t('company.timezoneHint')}
              />
            </div>
            <AddressFields />
          </CardContent>
          <CardFooter className="justify-end">
            <Button type="submit" loading={save.isPending} disabled={!form.formState.isDirty}>
              <Save aria-hidden="true" />
              {t('common.save')}
            </Button>
          </CardFooter>
        </Card>
      </form>
    </Form>
  )
}

export function CompanyPage() {
  const { t } = useTranslation()
  const query = useQuery({ queryKey: companyKeys.current, queryFn: companyApi.get })

  return (
    <div className="grid gap-6">
      <PageHeader title={t('company.title')} description={t('company.description')} />
      {query.isPending && (
        <div aria-busy="true" aria-label={t('common.loading')}>
          <Skeleton className="h-96" />
        </div>
      )}
      {query.isError && <QueryError error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} />}
      {query.data && <CompanyEditor key={query.data.version} company={query.data} />}
      <LoyaltyProgramCard />
      {query.data && <WebhookSecrets />}
    </div>
  )
}

function WebhookSecrets() {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const secrets = useQuery({
    queryKey: companyKeys.secrets,
    queryFn: companyApi.webhookSecrets,
    enabled: open,
  })

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('company.webhookSecrets')}</CardTitle>
        <CardDescription>{t('company.webhookSecretsHint')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3">
        {!open ? (
          <Button type="button" variant="secondary" onClick={() => setOpen(true)}>
            {t('company.showWebhookSecrets')}
          </Button>
        ) : null}
        {secrets.isError ? <QueryError error={secrets.error} onRetry={() => void secrets.refetch()} /> : null}
        {secrets.data ? (
          <dl className="grid gap-3 text-sm">
            <div>
              <dt className="text-muted-foreground">{t('company.paymentSecret')}</dt>
              <dd className="font-mono break-all">{secrets.data.payment}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">{t('company.billingSecret')}</dt>
              <dd className="font-mono break-all">{secrets.data.billing}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">{t('company.marketplaceSecret')}</dt>
              <dd className="font-mono break-all">{secrets.data.marketplace}</dd>
            </div>
          </dl>
        ) : null}
      </CardContent>
    </Card>
  )
}
