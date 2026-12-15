import * as React from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, ExternalLink } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { authKeys } from '@/features/auth/api/auth-api'
import { useAuthorization } from '@/features/auth/hooks/use-current-user'
import { PERMISSIONS } from '@/features/auth/types'
import { storeKeys, storesApi, type StorePayload } from '@/features/stores/api/stores-api'
import { applyMask } from '@/lib/format'
import { PHONE_PATTERN, SLUG_PATTERN } from '@/lib/forms'
import { useSessionStore } from '@/stores/session-store'

function digits(value: string) {
  return value.replace(/\D/g, '')
}

export function DeliveryAccessCard() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { user, can } = useAuthorization()
  const canManageStores = can(PERMISSIONS.storesManage)
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const summary = user?.stores.find((store) => store.id === activeStoreId) ?? user?.stores[0]
  const stores = useQuery({
    queryKey: storeKeys.all,
    queryFn: storesApi.list,
    enabled: canManageStores && Boolean(summary),
  })
  const current = stores.data?.find((store) => store.id === summary?.id)
  const serverSlug = current?.slug ?? summary?.slug ?? ''
  const [draft, setDraft] = React.useState<{ storeId: string; slug: string; whatsapp: string } | null>(null)
  const slug = draft && draft.storeId === summary?.id ? draft.slug : serverSlug
  const whatsapp = draft && draft.storeId === summary?.id ? draft.whatsapp : (current?.whatsapp ?? '')

  const save = useMutation({
    mutationFn: (next: { slug: string; whatsapp: string }) => {
      if (!current) throw new Error(t('deliveryAccess.missing'))
      const payload: StorePayload = {
        name: current.name,
        slug: next.slug,
        type: current.type,
        document: current.document,
        email: current.email,
        phone: current.phone,
        whatsapp: next.whatsapp.trim() || undefined,
        address: current.address,
        timezone: current.timezone,
        primaryColor: current.primaryColor,
        version: current.version,
      }
      return storesApi.update(current.id, payload)
    },
    onSuccess: async () => {
      setDraft(null)
      toast.success(t('deliveryAccess.saved'))
      await queryClient.invalidateQueries({ queryKey: storeKeys.all })
      await queryClient.invalidateQueries({ queryKey: authKeys.me })
    },
    onError: (error) => toastApiError(error),
  })

  const publicSlug = (current?.slug ?? summary?.slug ?? '').trim()
  const path = publicSlug ? `/loja/${publicSlug}` : null
  const url = path ? `${window.location.origin}${path}` : null

  return (
    <Card>
      <CardHeader>
        <div>
          <CardTitle>{t('deliveryAccess.title')}</CardTitle>
          <CardDescription>{t('deliveryAccess.description')}</CardDescription>
        </div>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        {url && path ? (
          <p className="break-all rounded-lg bg-muted/60 px-3 py-2 font-mono text-sm">
            <a href={path} target="_blank" rel="noreferrer">{url}</a>
          </p>
        ) : (
          <p className="text-sm text-muted-foreground">{t('deliveryAccess.missing')}</p>
        )}
        <div className="flex flex-wrap gap-2">
          {path ? (
            <Button asChild>
              <a href={path} target="_blank" rel="noreferrer">
                <ExternalLink aria-hidden="true" />
                {t('deliveryAccess.openMenu')}
              </a>
            </Button>
          ) : null}
          {url ? (
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                void navigator.clipboard.writeText(url).then(
                  () => toast.success(t('deliveryAccess.copied')),
                  () => toast.error(t('errors.unexpectedDescription')),
                )
              }}
            >
              <Copy aria-hidden="true" />
              {t('deliveryAccess.copy')}
            </Button>
          ) : null}
        </div>
        {canManageStores && current ? (
          <form
            className="grid gap-2 sm:max-w-md"
            onSubmit={(event) => {
              event.preventDefault()
              const nextSlug = slug.trim()
              const nextWhatsapp = whatsapp.trim()
              if (!SLUG_PATTERN.test(nextSlug) || nextSlug.length === 0) {
                toast.error(t('validation.slug'))
                return
              }
              if (!PHONE_PATTERN.test(nextWhatsapp)) {
                toast.error(t('validation.phone'))
                return
              }
              save.mutate({ slug: nextSlug, whatsapp: nextWhatsapp })
            }}
          >
            <Label htmlFor="delivery-slug">{t('deliveryAccess.slug')}</Label>
            <Input
              id="delivery-slug"
              value={slug}
              onChange={(event) => {
                if (!summary) return
                setDraft({ storeId: summary.id, slug: event.target.value, whatsapp })
              }}
              autoComplete="off"
              spellCheck={false}
            />
            <p className="text-xs text-muted-foreground">{t('deliveryAccess.slugHint')}</p>
            <Label htmlFor="delivery-whatsapp">{t('deliveryAccess.whatsapp')}</Label>
            <Input
              id="delivery-whatsapp"
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              value={applyMask('phone', whatsapp)}
              onChange={(event) => {
                if (!summary) return
                setDraft({
                  storeId: summary.id,
                  slug,
                  whatsapp: applyMask('phone', event.target.value),
                })
              }}
            />
            <p className="text-xs text-muted-foreground">{t('deliveryAccess.whatsappHint')}</p>
            <Button
              type="submit"
              variant="outline"
              className="w-fit"
              disabled={
                save.isPending
                || (slug.trim() === current.slug && digits(whatsapp) === digits(current.whatsapp ?? ''))
              }
            >
              {t('deliveryAccess.save')}
            </Button>
          </form>
        ) : null}
      </CardContent>
    </Card>
  )
}
