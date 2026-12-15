import { Clock, MapPin, MessageCircle, Phone } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import type { PublicStore } from '../api/delivery-api'
import { clock, formatStoreAddress, todayWeekday, whatsappHref } from '../lib/storefront-contact'

export function StorefrontFooter({
  store,
  whatsappText,
}: {
  store?: PublicStore | null
  /** Prefill do WhatsApp (ex.: pedido em acompanhamento). */
  whatsappText?: string
}) {
  const { t } = useTranslation()
  if (!store) return null

  const address = formatStoreAddress(store.address)
  const today = store.hours.find((row) => row.weekday === todayWeekday())
  const hoursLabel = !today || today.closed || !today.openTime
    ? t('storefront.footerClosedToday')
    : t('storefront.footerHoursToday', {
        open: clock(today.openTime),
        close: clock(today.closeTime),
      })
  const wa = whatsappHref(store.whatsapp?.trim() || store.phone, whatsappText)

  return (
    <footer className="mt-10 border-t bg-card">
      <div className="mx-auto flex max-w-6xl flex-col gap-5 px-4 py-8">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="grid min-w-0 gap-2">
            <p className="text-base font-semibold">{store.name}</p>
            <ul className="grid gap-1.5 text-sm text-muted-foreground">
              <li className="flex items-start gap-2">
                <Clock className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span>{hoursLabel}</span>
              </li>
              {address ? (
                <li className="flex items-start gap-2">
                  <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                  <span>{address}</span>
                </li>
              ) : null}
              {store.phone ? (
                <li className="flex items-start gap-2">
                  <Phone className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                  <a href={`tel:${store.phone}`} className="underline-offset-4 hover:underline">
                    {store.phone}
                  </a>
                </li>
              ) : null}
            </ul>
          </div>
          {wa ? (
            <Button asChild className="w-full shrink-0 sm:w-auto">
              <a href={wa} target="_blank" rel="noreferrer">
                <MessageCircle aria-hidden="true" />
                {t('storefront.whatsappCta')}
              </a>
            </Button>
          ) : null}
        </div>
        <p className="text-xs text-muted-foreground">{t('storefront.footerNote')}</p>
      </div>
    </footer>
  )
}
