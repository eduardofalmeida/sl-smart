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
import { deliveryApi, type DeliveryOrder } from '../api/delivery-api'
import { PREVIOUS_STEP } from '../lib/delivery-steps'

const MAX_REASON = 255

export function StepBackDialog({
  order,
  onOpenChange,
  onDone,
}: {
  order: DeliveryOrder | null
  onOpenChange: (open: boolean) => void
  onDone: () => void
}) {
  const { t } = useTranslation()
  const [reason, setReason] = React.useState('')
  const target = order ? PREVIOUS_STEP[order.status] : undefined
  const mutation = useMutation({
    mutationFn: (payload: { id: string; reason: string }) => deliveryApi.stepBack(payload.id, payload.reason),
    onSuccess: () => {
      toast.success(t('delivery.steppedBack'))
      setReason('')
      onOpenChange(false)
      onDone()
    },
    onError: (error) => toastApiError(error),
  })
  const trimmed = reason.trim()

  return (
    <Dialog
      open={!!order}
      onOpenChange={(open) => {
        if (mutation.isPending) return
        if (!open) setReason('')
        onOpenChange(open)
      }}
    >
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{t('delivery.stepBackTitle', { number: order?.number ?? '' })}</DialogTitle>
          <DialogDescription>
            {target ? t('delivery.stepBackDescription', { step: t(`delivery.board.${target}`) }) : null}
            {order?.status === 'DISPATCHED' ? ` ${t('delivery.stepBackCourier')}` : null}
          </DialogDescription>
        </DialogHeader>
        <form
          id="delivery-step-back"
          className="grid gap-2"
          onSubmit={(event) => {
            event.preventDefault()
            if (order && trimmed) mutation.mutate({ id: order.id, reason: trimmed })
          }}
        >
          <Label htmlFor="delivery-step-back-reason">{t('delivery.stepBackReason')}</Label>
          <Textarea
            id="delivery-step-back-reason"
            value={reason}
            maxLength={MAX_REASON}
            required
            aria-describedby="delivery-step-back-hint"
            onChange={(event) => setReason(event.target.value)}
          />
          <p id="delivery-step-back-hint" className="text-xs text-muted-foreground">
            {t('delivery.stepBackHint')}
          </p>
        </form>
        <DialogFooter>
          <Button variant="outline" type="button" disabled={mutation.isPending} onClick={() => onOpenChange(false)}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="delivery-step-back" disabled={!trimmed} loading={mutation.isPending}>
            {t('delivery.stepBack')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
