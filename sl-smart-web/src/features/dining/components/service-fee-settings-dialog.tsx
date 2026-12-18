import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Switch } from '@/components/ui/switch'
import { maskDecimal, parseDecimal } from '@/lib/format'
import { toastApiError } from '@/lib/toast-api-error'
import { diningApi, diningKeys, type ServiceFeeSettings } from '../api/dining-api'

/** Configuração da taxa de serviço da loja ativa (D-124). */
export function ServiceFeeSettingsDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  const settings = useQuery({ queryKey: diningKeys.serviceFee, queryFn: diningApi.serviceFeeSettings, enabled: open })

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{t('dining.serviceFee.settingsTitle')}</DialogTitle>
          <DialogDescription>{t('dining.serviceFee.settingsDescription')}</DialogDescription>
        </DialogHeader>
        {settings.isError ? <QueryError error={settings.error} onRetry={() => void settings.refetch()} /> : null}
        {settings.isPending ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {settings.data ? (
          <SettingsForm key={`${settings.data.enabled}-${settings.data.percent}`} current={settings.data} onDone={() => onOpenChange(false)} />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function SettingsForm({ current, onDone }: { current: ServiceFeeSettings; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [enabled, setEnabled] = React.useState(current.enabled)
  const [percent, setPercent] = React.useState(maskDecimal(String(current.percent), 2))
  const value = parseDecimal(percent)
  const invalid = value === undefined || Number(value) < 0 || Number(value) > 30
  const save = useMutation({
    mutationFn: () => diningApi.updateServiceFeeSettings({ enabled, percent: value ?? '0' }),
    onSuccess: (next) => {
      queryClient.setQueryData(diningKeys.serviceFee, next)
      toast.success(t('dining.serviceFee.settingsSaved'))
      onDone()
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <form
      className="grid gap-4"
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        if (!invalid) save.mutate()
      }}
    >
      <div className="flex items-center justify-between gap-3">
        <Label htmlFor="service-fee-enabled">{t('dining.serviceFee.enabled')}</Label>
        <Switch id="service-fee-enabled" checked={enabled} onCheckedChange={setEnabled} />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor="service-fee-percent">{t('dining.serviceFee.percent')}</Label>
        <Input
          id="service-fee-percent"
          inputMode="decimal"
          value={percent}
          disabled={!enabled}
          aria-invalid={invalid || undefined}
          aria-describedby="service-fee-percent-hint"
          onChange={(event) => setPercent(maskDecimal(event.target.value, 2))}
        />
        <p id="service-fee-percent-hint" className={invalid ? 'text-xs text-destructive' : 'text-xs text-muted-foreground'}>
          {invalid ? t('dining.serviceFee.percentRange') : t('dining.serviceFee.percentHint')}
        </p>
      </div>
      <DialogFooter>
        <Button type="button" variant="outline" disabled={save.isPending} onClick={onDone}>{t('common.cancel')}</Button>
        <Button type="submit" disabled={invalid} loading={save.isPending}>{t('common.save')}</Button>
      </DialogFooter>
    </form>
  )
}
