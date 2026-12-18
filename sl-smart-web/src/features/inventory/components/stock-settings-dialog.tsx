import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { QueryError } from '@/components/feedback/query-error'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { toastApiError } from '@/lib/toast-api-error'
import { inventoryApi, inventoryKeys, SHORTAGE_POLICIES, type ShortagePolicy } from '../api/inventory-api'

/** O que a venda faz quando falta insumo (D-126): avisar e vender, bloquear ou ignorar. */
export function StockSettingsDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const { t } = useTranslation()
  const settings = useQuery({ queryKey: inventoryKeys.settings, queryFn: inventoryApi.stockSettings, enabled: open })
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{t('inventory.settings.title')}</DialogTitle>
          <DialogDescription>{t('inventory.settings.description')}</DialogDescription>
        </DialogHeader>
        {settings.isError ? <QueryError error={settings.error} onRetry={() => void settings.refetch()} /> : null}
        {settings.isPending ? <p className="text-sm text-muted-foreground">{t('common.loading')}</p> : null}
        {settings.data ? (
          <SettingsForm key={settings.data.shortagePolicy} current={settings.data.shortagePolicy} onDone={() => onOpenChange(false)} />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function SettingsForm({ current, onDone }: { current: ShortagePolicy; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [policy, setPolicy] = React.useState<ShortagePolicy>(current)
  const save = useMutation({
    mutationFn: () => inventoryApi.updateStockSettings(policy),
    onSuccess: (next) => {
      queryClient.setQueryData(inventoryKeys.settings, next)
      toast.success(t('inventory.settings.saved'))
      onDone()
    },
    onError: (error) => toastApiError(error),
  })
  return (
    <>
      <RadioGroup
        value={policy}
        onValueChange={(value) => setPolicy(value as ShortagePolicy)}
        aria-label={t('inventory.settings.shortageLabel')}
        className="grid gap-3"
      >
        {SHORTAGE_POLICIES.map((value) => (
          <div key={value} className="flex items-start gap-3">
            <RadioGroupItem value={value} id={`shortage-${value}`} className="mt-1" />
            <Label htmlFor={`shortage-${value}`} className="grid gap-1 font-normal">
              <span className="font-medium">{t(`inventory.settings.policies.${value}`)}</span>
              <span className="text-sm text-muted-foreground">{t(`inventory.settings.policyHints.${value}`)}</span>
            </Label>
          </div>
        ))}
      </RadioGroup>
      <DialogFooter>
        <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>
          {t('common.cancel')}
        </Button>
        <Button type="button" onClick={() => save.mutate()} loading={save.isPending}>
          {t('common.save')}
        </Button>
      </DialogFooter>
    </>
  )
}
