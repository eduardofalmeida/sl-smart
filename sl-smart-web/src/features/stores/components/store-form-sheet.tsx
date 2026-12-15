import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save, Trash2, Upload } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { toastApiError } from '@/lib/toast-api-error'
import { z } from 'zod'
import { ADDRESS_FIELDS, addressSchema, toAddressForm, toAddressPayload, type AddressForm } from '@/components/forms/address'
import { AddressFields } from '@/components/forms/address-fields'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { SelectField, TextField } from '@/components/ui/form-fields'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { authKeys } from '@/features/auth/api/auth-api'
import { STORE_TYPES, type StoreType } from '@/features/auth/types'
import { emptyToUndefined } from '@/lib/format'
import { COLOR_PATTERN, EMAIL_PATTERN, PHONE_PATTERN, reportFormError, SLUG_PATTERN } from '@/lib/forms'
import { BRAZIL_TIMEZONES, DEFAULT_TIMEZONE } from '@/lib/timezones'
import { storeKeys, storesApi, type Store } from '../api/stores-api'

const LOGO_MAX_BYTES = 5 * 1024 * 1024
const LOGO_ACCEPT = 'image/jpeg,image/png,image/webp'

interface StoreForm {
  name: string
  slug: string
  type: string
  document: string
  email: string
  phone: string
  whatsapp: string
  timezone: string
  primaryColor: string
  address: AddressForm
}

const FIELDS = [
  'name', 'slug', 'type', 'document', 'email', 'phone', 'whatsapp', 'timezone', 'primaryColor', ...ADDRESS_FIELDS,
] as const

function toForm(store: Store | undefined): StoreForm {
  return {
    name: store?.name ?? '',
    slug: store?.slug ?? '',
    type: store?.type ?? '',
    document: store?.document ?? '',
    email: store?.email ?? '',
    phone: store?.phone ?? '',
    whatsapp: store?.whatsapp ?? '',
    timezone: store?.timezone ?? DEFAULT_TIMEZONE,
    primaryColor: store?.primaryColor ?? '',
    address: toAddressForm(store?.address),
  }
}

interface StoreFormSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** Loja em edição; ausente para cadastro. */
  store?: Store
}

function StoreFormContent({ store, onDone }: { store?: Store; onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [pendingLogo, setPendingLogo] = React.useState<File | null>(null)
  const pendingPreview = React.useMemo(
    () => (pendingLogo ? URL.createObjectURL(pendingLogo) : null),
    [pendingLogo],
  )
  React.useEffect(() => {
    return () => {
      if (pendingPreview) URL.revokeObjectURL(pendingPreview)
    }
  }, [pendingPreview])

  const schema = z.object({
    name: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
    slug: z.string().trim().max(60, t('validation.maxLength', { count: 60 })).regex(SLUG_PATTERN, t('validation.slug')),
    type: z.string().min(1, t('validation.required')),
    document: z.string().trim(),
    email: z.string().trim().refine((v) => v === '' || EMAIL_PATTERN.test(v), t('validation.email')),
    phone: z.string().trim().regex(PHONE_PATTERN, t('validation.phone')),
    whatsapp: z.string().trim().regex(PHONE_PATTERN, t('validation.phone')),
    timezone: z.string().min(1, t('validation.required')),
    primaryColor: z.string().trim().regex(COLOR_PATTERN, t('validation.color')),
    address: addressSchema(t),
  })

  const form = useForm<StoreForm>({ resolver: zodResolver(schema), defaultValues: toForm(store) })

  const save = useMutation({
    mutationFn: (values: StoreForm) => {
      const payload = {
        name: values.name.trim(),
        slug: emptyToUndefined(values.slug),
        type: values.type as StoreType,
        document: emptyToUndefined(values.document),
        email: emptyToUndefined(values.email),
        phone: emptyToUndefined(values.phone),
        whatsapp: emptyToUndefined(values.whatsapp),
        timezone: values.timezone,
        primaryColor: emptyToUndefined(values.primaryColor),
        address: toAddressPayload(values.address),
      }
      return store ? storesApi.update(store.id, { ...payload, version: store.version }) : storesApi.create(payload)
    },
    onSuccess: async (saved) => {
      let logoFailed = false
      if (!store && pendingLogo) {
        try {
          await storesApi.uploadLogo(saved.id, pendingLogo)
        } catch (error) {
          logoFailed = true
          toastApiError(error)
        }
      }
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: storeKeys.all }),
        queryClient.invalidateQueries({ queryKey: authKeys.me }),
      ])
      toast.success(
        logoFailed ? t('stores.createdLogoFailed') : store ? t('stores.updated') : t('stores.created'),
      )
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS),
  })

  const typeOptions = STORE_TYPES.map((type) => ({ value: type, label: t(`stores.types.${type}`) }))

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-4">
          {store ? (
            <StoreLogoEditor store={store} />
          ) : (
            <PendingStoreLogo
              previewUrl={pendingPreview}
              onPick={(file) => {
                if (file.size > LOGO_MAX_BYTES) {
                  toast.error(t('stores.logoTooLarge'))
                  return
                }
                setPendingLogo(file)
              }}
              onClear={() => setPendingLogo(null)}
            />
          )}
          <TextField name="name" label={t('common.name')} />
          <div className="grid gap-4 sm:grid-cols-2">
            <SelectField name="type" label={t('stores.type')} options={typeOptions} placeholder={t('common.select')} />
            <TextField name="slug" label={t('stores.slug')} description={t('stores.slugHint')} />
            <TextField name="document" label={t('stores.document')} description={t('stores.documentHint')} mask="document" />
            <TextField name="email" label={t('common.email')} type="email" autoComplete="email" />
            <TextField name="phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="tel" />
            <TextField name="whatsapp" label={t('stores.whatsapp')} type="tel" mask="phone" />
            <SelectField name="timezone" label={t('common.timezone')} options={BRAZIL_TIMEZONES} />
            <TextField name="primaryColor" label={t('stores.primaryColor')} placeholder="#RRGGBB" description={t('stores.primaryColorHint')} />
          </div>
          <AddressFields />
        </SheetBody>
        <SheetFooter className="sm:flex-row sm:justify-end">
          <Button type="button" variant="outline" onClick={onDone} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" loading={save.isPending}>
            <Save aria-hidden="true" />
            {t('common.save')}
          </Button>
        </SheetFooter>
      </form>
    </Form>
  )
}

function PendingStoreLogo({
  previewUrl,
  onPick,
  onClear,
}: {
  previewUrl: string | null
  onPick: (file: File) => void
  onClear: () => void
}) {
  const { t } = useTranslation()
  return (
    <div className="grid gap-3 rounded-lg border p-3">
      <p className="text-sm font-medium">{t('stores.logo')}</p>
      <p className="text-xs text-muted-foreground">{t('stores.logoHint')}</p>
      {previewUrl ? <img src={previewUrl} alt="" className="size-20 rounded-lg object-cover" /> : null}
      <div className="flex flex-wrap gap-2">
        <label className="inline-flex h-8 cursor-pointer items-center gap-2 rounded-md border border-input px-3 text-xs font-medium">
          <Upload className="size-4" aria-hidden="true" />
          {t('stores.logoUpload')}
          <input
            type="file"
            accept={LOGO_ACCEPT}
            className="sr-only"
            aria-label={t('stores.logoUpload')}
            onChange={(event) => {
              const file = event.target.files?.[0]
              event.target.value = ''
              if (file) onPick(file)
            }}
          />
        </label>
        {previewUrl ? (
          <Button type="button" variant="ghost" size="sm" onClick={onClear}>
            <Trash2 aria-hidden="true" />
            {t('stores.logoRemove')}
          </Button>
        ) : null}
      </div>
    </div>
  )
}

function StoreLogoEditor({ store }: { store: Store }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [logoUrl, setLogoUrl] = React.useState(store.logoUrl)
  const [thumbnailUrl, setThumbnailUrl] = React.useState(store.logoThumbnailUrl)
  const refresh = async (updated: Store) => {
    setLogoUrl(updated.logoUrl)
    setThumbnailUrl(updated.logoThumbnailUrl)
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: storeKeys.all }),
      queryClient.invalidateQueries({ queryKey: authKeys.me }),
    ])
  }
  const upload = useMutation({
    mutationFn: (file: File) => storesApi.uploadLogo(store.id, file),
    onSuccess: async (updated) => {
      await refresh(updated)
      toast.success(t('stores.logoUpdated'))
    },
    onError: (error) => toastApiError(error),
  })
  const remove = useMutation({
    mutationFn: () => storesApi.removeLogo(store.id),
    onSuccess: async (updated) => {
      await refresh(updated)
      toast.success(t('stores.logoRemoved'))
    },
    onError: (error) => toastApiError(error),
  })

  return (
    <div className="grid gap-3 rounded-lg border p-3">
      <p className="text-sm font-medium">{t('stores.logo')}</p>
      <p className="text-xs text-muted-foreground">{t('stores.logoHint')}</p>
      {thumbnailUrl && <img src={thumbnailUrl} alt="" className="size-20 rounded-lg object-cover" />}
      <div className="flex flex-wrap gap-2">
        <label className="inline-flex h-8 cursor-pointer items-center gap-2 rounded-md border border-input px-3 text-xs font-medium">
          <Upload className="size-4" aria-hidden="true" />
          {upload.isPending ? t('common.loading') : t('stores.logoUpload')}
          <input
            type="file"
            accept={LOGO_ACCEPT}
            className="sr-only"
            aria-label={t('stores.logoUpload')}
            disabled={upload.isPending}
            onChange={(event) => {
              const file = event.target.files?.[0]
              event.target.value = ''
              if (!file) return
              if (file.size > LOGO_MAX_BYTES) {
                toast.error(t('stores.logoTooLarge'))
                return
              }
              upload.mutate(file)
            }}
          />
        </label>
        {logoUrl && (
          <Button type="button" variant="ghost" size="sm" loading={remove.isPending} onClick={() => remove.mutate()}>
            <Trash2 aria-hidden="true" />
            {t('stores.logoRemove')}
          </Button>
        )}
      </div>
    </div>
  )
}

export function StoreFormSheet({ open, onOpenChange, store }: StoreFormSheetProps) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="2xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{store ? t('stores.editTitle') : t('stores.createTitle')}</SheetTitle>
          <SheetDescription>{t('stores.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && <StoreFormContent key={store?.id ?? 'new'} store={store} onDone={() => onOpenChange(false)} />}
      </SheetContent>
    </Sheet>
  )
}
