import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { toastApiError } from '@/lib/toast-api-error'
import { companyApi, companyKeys, type LoyaltySettings } from '../api/company-api'

export function LoyaltyProgramCard() {
  const { t } = useTranslation()
  const query = useQuery({ queryKey: companyKeys.loyalty, queryFn: companyApi.loyalty })

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('company.loyaltyTitle')}</CardTitle>
        <CardDescription>{t('company.loyaltyHint')}</CardDescription>
      </CardHeader>
      {query.isPending ? (
        <CardContent>
          <Skeleton className="h-24" aria-label={t('common.loading')} />
        </CardContent>
      ) : null}
      {query.isError ? (
        <CardContent>
          <QueryError error={query.error} onRetry={() => void query.refetch()} retrying={query.isFetching} />
        </CardContent>
      ) : null}
      {query.data ? <LoyaltyEditor key={query.data.version} settings={query.data} /> : null}
    </Card>
  )
}

function LoyaltyEditor({ settings }: { settings: LoyaltySettings }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [enabled, setEnabled] = useState(settings.enabled)
  const [reaisPerPoint, setReaisPerPoint] = useState(String(settings.reaisPerPoint))
  const parsed = Number(reaisPerPoint)
  const valid = Number.isInteger(parsed) && parsed >= 1 && parsed <= 1000
  const save = useMutation({
    mutationFn: () => companyApi.updateLoyalty({ enabled, reaisPerPoint: parsed, version: settings.version }),
    onSuccess: (data) => {
      toast.success(t('company.loyaltySaved'))
      queryClient.setQueryData(companyKeys.loyalty, data)
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <>
      <CardContent className="grid gap-4">
        <label htmlFor="loyalty-enabled" className="flex items-center gap-2 text-sm">
          <Checkbox
            id="loyalty-enabled"
            checked={enabled}
            onCheckedChange={(value) => setEnabled(value === true)}
          />
          {t('company.loyaltyEnabled')}
        </label>
        <div className="grid max-w-xs gap-2">
          <Label htmlFor="reais-per-point">{t('company.reaisPerPoint')}</Label>
          <Input
            id="reais-per-point"
            type="number"
            inputMode="numeric"
            min={1}
            max={1000}
            step={1}
            value={reaisPerPoint}
            onChange={(event) => setReaisPerPoint(event.target.value)}
            aria-describedby="reais-per-point-hint"
          />
          <p id="reais-per-point-hint" className="text-xs text-muted-foreground">
            {t('company.reaisPerPointHint')}
          </p>
        </div>
      </CardContent>
      <CardFooter>
        <Button type="button" loading={save.isPending} disabled={!valid} onClick={() => save.mutate()}>
          {t('company.saveLoyalty')}
        </Button>
      </CardFooter>
    </>
  )
}
