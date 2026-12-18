import * as React from 'react'
import { useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { toastApiError } from '@/lib/toast-api-error'
import { diningApi, type Tab } from '../api/dining-api'
import { formatPercent } from './service-fee-value'

/** Remove ou reativa a taxa de serviço da comanda com motivo obrigatório (D-124). */
export function ServiceFeeDialog({
  tab,
  open,
  onOpenChange,
  onDone,
}: {
  tab: Tab
  open: boolean
  onOpenChange: (open: boolean) => void
  onDone: (tab: Tab) => void
}) {
  const { t } = useTranslation()
  const [reason, setReason] = React.useState('')
  const waiving = !tab.serviceFeeWaived
  const mutation = useMutation({
    mutationFn: (text: string) => diningApi.setServiceFee(tab.id, waiving, text),
    onSuccess: (next) => {
      toast.success(waiving ? t('dining.serviceFee.removed') : t('dining.serviceFee.restored'))
      setReason('')
      onOpenChange(false)
      onDone(next)
    },
    onError: (error) => toastApiError(error),
  })
  const trimmed = reason.trim()
  const percent = formatPercent(tab.serviceFeePercent)

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (mutation.isPending) return
        if (!next) setReason('')
        onOpenChange(next)
      }}
    >
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{waiving ? t('dining.serviceFee.removeTitle') : t('dining.serviceFee.restoreTitle')}</DialogTitle>
          <DialogDescription>
            {waiving
              ? t('dining.serviceFee.removeDescription', { percent, number: tab.number })
              : t('dining.serviceFee.restoreDescription', { percent, number: tab.number })}
          </DialogDescription>
        </DialogHeader>
        <form
          id="tab-service-fee"
          className="grid gap-2"
          onSubmit={(event) => {
            event.preventDefault()
            if (trimmed) mutation.mutate(trimmed)
          }}
        >
          <Label htmlFor="tab-service-fee-reason">{t('dining.serviceFee.reason')}</Label>
          <Textarea
            id="tab-service-fee-reason"
            value={reason}
            maxLength={255}
            required
            aria-describedby="tab-service-fee-hint"
            onChange={(event) => setReason(event.target.value)}
          />
          <p id="tab-service-fee-hint" className="text-xs text-muted-foreground">{t('dining.serviceFee.reasonHint')}</p>
        </form>
        <DialogFooter>
          <Button type="button" variant="outline" disabled={mutation.isPending} onClick={() => onOpenChange(false)}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="tab-service-fee" disabled={!trimmed} loading={mutation.isPending}>
            {waiving ? t('dining.serviceFee.remove') : t('dining.serviceFee.restore')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
