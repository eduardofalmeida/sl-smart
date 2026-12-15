import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Save } from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Form, FormField, FormItem, FormMessage } from '@/components/ui/form'
import { TextField } from '@/components/ui/form-fields'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useCurrentUser } from '@/features/auth/hooks/use-current-user'
import { emptyToUndefined, parseDecimal } from '@/lib/format'
import { EMAIL_PATTERN, passwordProblem, PHONE_PATTERN, reportFormError } from '@/lib/forms'
import {
  userKeys,
  usersApi,
  type PermissionDefinition,
  type PermissionEffect,
  type Role,
  type User,
} from '../api/users-api'

export const OWNER_ROLE = 'OWNER'

type OverrideChoice = 'DEFAULT' | PermissionEffect

interface UserForm {
  fullName: string
  email: string
  phone: string
  password: string
  roles: string[]
  storeIds: string[]
  overrides: Record<string, OverrideChoice>
  maxDiscountPercent: string
  operationPin: string
}

const FIELDS = ['fullName', 'email', 'phone', 'password', 'roles', 'storeIds', 'overrides', 'maxDiscountPercent', 'operationPin'] as const
const FIELD_MAP = { newPassword: 'password', permissionOverrides: 'overrides' }

interface UserFormSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  user?: User
  roles: Role[]
  permissions: PermissionDefinition[]
}

function UserFormContent({ user, roles, permissions, onDone }: Omit<UserFormSheetProps, 'open' | 'onOpenChange'> & { onDone: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { data: actor } = useCurrentUser()
  const actorIsOwner = actor?.roles.includes(OWNER_ROLE) ?? false
  const actorPermissions = React.useMemo(() => new Set(actor?.permissions ?? []), [actor])
  const visibleStores = actor?.stores ?? []
  const visibleStoreIds = new Set(visibleStores.map((store) => store.id))
  const isCreate = !user

  const schema = z
    .object({
      fullName: z.string().trim().min(1, t('validation.required')).max(120, t('validation.maxLength', { count: 120 })),
      email: z.string().trim(),
      phone: z.string().trim().regex(PHONE_PATTERN, t('validation.phone')),
      password: z.string(),
      roles: z.array(z.string()).min(1, t('users.validation.rolesRequired')),
      storeIds: z.array(z.string()),
      overrides: z.record(z.string(), z.enum(['DEFAULT', 'GRANT', 'REVOKE'])),
      maxDiscountPercent: z.string(),
      operationPin: z.string(),
    })
    .superRefine((values, ctx) => {
      if (!isCreate) return
      if (!EMAIL_PATTERN.test(values.email)) ctx.addIssue({ code: 'custom', path: ['email'], message: t('validation.email') })
      const problem = passwordProblem(values.password)
      if (problem) ctx.addIssue({ code: 'custom', path: ['password'], message: t(`validation.password.${problem}`) })
    })
    .refine((values) => values.roles.includes(OWNER_ROLE) || values.storeIds.length > 0, {
      path: ['storeIds'],
      message: t('users.validation.storesRequired'),
    })

  const form = useForm<UserForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      fullName: user?.fullName ?? '',
      email: user?.email ?? '',
      phone: user?.phone ?? '',
      password: '',
      roles: user?.roles ?? [],
      storeIds: user?.storeIds.filter((id) => visibleStoreIds.has(id)) ?? [],
      overrides: Object.fromEntries(
        permissions.map((permission) => [permission.code, user?.permissionOverrides[permission.code] ?? 'DEFAULT']),
      ),
      maxDiscountPercent: user?.maxDiscountPercent == null ? '' : String(user.maxDiscountPercent),
      operationPin: '',
    },
  })

  const selectedRoles = useWatch({ control: form.control, name: 'roles' })
  const isOwnerSelected = selectedRoles.includes(OWNER_ROLE)
  const inherited = new Set(roles.filter((role) => selectedRoles.includes(role.code)).flatMap((role) => role.permissions))
  const canAssignRole = (role: Role) =>
    actorIsOwner || (role.code !== OWNER_ROLE && role.permissions.every((code) => actorPermissions.has(code)))

  const save = useMutation({
    mutationFn: (values: UserForm) => {
      // Lojas que o usuário já tinha mas que não aparecem para quem edita (ex.: inativas) são preservadas.
      const hiddenStoreIds = user?.storeIds.filter((id) => !visibleStoreIds.has(id)) ?? []
      const payload = {
        fullName: values.fullName.trim(),
        phone: emptyToUndefined(values.phone),
        roles: values.roles,
        storeIds: values.roles.includes(OWNER_ROLE) ? [] : [...values.storeIds, ...hiddenStoreIds],
        permissionOverrides: Object.fromEntries(
          Object.entries(values.overrides).filter((entry): entry is [string, PermissionEffect] => entry[1] !== 'DEFAULT'),
        ),
        maxDiscountPercent: parseDecimal(values.maxDiscountPercent),
        operationPin: emptyToUndefined(values.operationPin),
      }
      return user
        ? usersApi.update(user.id, { ...payload, version: user.version })
        : usersApi.create({ ...payload, email: values.email.trim(), password: values.password })
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: userKeys.all })
      toast.success(user ? t('users.updated') : t('users.created'))
      onDone()
    },
    onError: (error) => reportFormError(error, form.setError, FIELDS, FIELD_MAP),
  })

  const modules = React.useMemo(() => {
    const grouped = new Map<string, PermissionDefinition[]>()
    for (const permission of permissions) {
      grouped.set(permission.module, [...(grouped.get(permission.module) ?? []), permission])
    }
    return [...grouped.entries()]
  }, [permissions])

  return (
    <Form {...form}>
      <form noValidate onSubmit={form.handleSubmit((values) => save.mutate(values))} className="flex min-h-0 flex-1 flex-col">
        <SheetBody className="grid gap-6">
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField name="fullName" label={t('users.fullName')} autoComplete="off" className="sm:col-span-2" />
            <TextField
              name="email"
              label={t('common.email')}
              type="email"
              autoComplete="off"
              disabled={!isCreate}
              description={isCreate ? t('users.emailHint') : t('users.emailLocked')}
            />
            <TextField name="phone" label={t('common.phone')} type="tel" mask="phone" autoComplete="off" />
            {isCreate && (
              <TextField
                name="password"
                label={t('users.provisionalPassword')}
                type="password"
                autoComplete="new-password"
                description={t('users.provisionalPasswordHint')}
                className="sm:col-span-2"
              />
            )}
            <TextField
              name="maxDiscountPercent"
              label={t('users.maxDiscount')}
              mask="money"
              currency={false}
              description={t('users.maxDiscountHint')}
            />
            <TextField
              name="operationPin"
              label={t('users.operationPin')}
              inputMode="numeric"
              autoComplete="off"
              description={t('users.operationPinHint')}
            />
          </div>

          <FormField
            control={form.control}
            name="roles"
            render={({ field }) => (
              <FormItem>
                <fieldset className="grid gap-3">
                  <legend className="mb-1 text-sm font-semibold">{t('users.roles')}</legend>
                  <div className="grid gap-2 sm:grid-cols-2">
                    {roles.map((role) => {
                      const id = `role-${role.code}`
                      const allowed = canAssignRole(role)
                      return (
                        <div key={role.code} className="flex items-start gap-3 rounded-lg border p-3">
                          <Checkbox
                            id={id}
                            checked={field.value.includes(role.code)}
                            disabled={!allowed}
                            aria-describedby={`${id}-description`}
                            onCheckedChange={(checked) =>
                              field.onChange(
                                checked === true ? [...field.value, role.code] : field.value.filter((code) => code !== role.code),
                              )
                            }
                          />
                          <div className="grid gap-0.5">
                            <Label htmlFor={id}>{role.name}</Label>
                            <p id={`${id}-description`} className="text-xs text-muted-foreground">
                              {allowed ? role.description : t('users.roleNotAssignable')}
                            </p>
                          </div>
                        </div>
                      )
                    })}
                  </div>
                </fieldset>
                <FormMessage />
              </FormItem>
            )}
          />

          {isOwnerSelected ? (
            <p className="rounded-lg bg-muted/60 p-3 text-sm text-muted-foreground">{t('users.ownerAllStores')}</p>
          ) : (
            <FormField
              control={form.control}
              name="storeIds"
              render={({ field }) => (
                <FormItem>
                  <fieldset className="grid gap-3">
                    <legend className="mb-1 text-sm font-semibold">{t('users.stores')}</legend>
                    <div className="grid gap-2 sm:grid-cols-2">
                      {visibleStores.map((store) => {
                        const id = `store-${store.id}`
                        return (
                          <div key={store.id} className="flex items-center gap-3 rounded-lg border p-3">
                            <Checkbox
                              id={id}
                              checked={field.value.includes(store.id)}
                              onCheckedChange={(checked) =>
                                field.onChange(
                                  checked === true ? [...field.value, store.id] : field.value.filter((value) => value !== store.id),
                                )
                              }
                            />
                            <Label htmlFor={id}>{store.name}</Label>
                          </div>
                        )
                      })}
                    </div>
                  </fieldset>
                  <FormMessage />
                </FormItem>
              )}
            />
          )}

          <FormField
            control={form.control}
            name="overrides"
            render={({ field }) => (
              <FormItem>
                <fieldset className="grid gap-3">
                  <legend className="mb-1 text-sm font-semibold">{t('users.overrides')}</legend>
                  <p className="text-xs text-muted-foreground">{t('users.overridesHint')}</p>
                  {modules.map(([module, items]) => (
                    <div key={module} className="grid gap-2">
                      <h3 className="text-xs font-medium text-muted-foreground">
                        {t(`users.modules.${module}`, { defaultValue: module })}
                      </h3>
                      {items.map((permission) => {
                        const id = `perm-${permission.code}`
                        const canGrant = actorIsOwner || actorPermissions.has(permission.code)
                        const value = field.value[permission.code] ?? 'DEFAULT'
                        return (
                          <div key={permission.code} className="flex flex-col gap-2 rounded-lg border p-3 sm:flex-row sm:items-center sm:justify-between">
                            <div className="grid gap-0.5">
                              <Label htmlFor={id} className="flex items-center gap-2">
                                {permission.name}
                                {inherited.has(permission.code) && <Badge variant="secondary">{t('users.inherited')}</Badge>}
                              </Label>
                              <p className="text-xs text-muted-foreground">{permission.description}</p>
                            </div>
                            <Select
                              value={value}
                              onValueChange={(next) => field.onChange({ ...field.value, [permission.code]: next as OverrideChoice })}
                            >
                              <SelectTrigger id={id} className="sm:w-40">
                                <SelectValue />
                              </SelectTrigger>
                              <SelectContent>
                                <SelectItem value="DEFAULT">{t('users.overrideChoices.DEFAULT')}</SelectItem>
                                <SelectItem value="GRANT" disabled={!canGrant}>
                                  {t('users.overrideChoices.GRANT')}
                                </SelectItem>
                                <SelectItem value="REVOKE">{t('users.overrideChoices.REVOKE')}</SelectItem>
                              </SelectContent>
                            </Select>
                          </div>
                        )
                      })}
                    </div>
                  ))}
                </fieldset>
                <FormMessage />
              </FormItem>
            )}
          />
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

export function UserFormSheet({ open, onOpenChange, user, roles, permissions }: UserFormSheetProps) {
  const { t } = useTranslation()
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" size="2xl" closeLabel={t('common.close')}>
        <SheetHeader>
          <SheetTitle>{user ? t('users.editTitle') : t('users.createTitle')}</SheetTitle>
          <SheetDescription>{user ? user.email : t('users.formDescription')}</SheetDescription>
        </SheetHeader>
        {open && (
          <UserFormContent
            key={user?.id ?? 'new'}
            user={user}
            roles={roles}
            permissions={permissions}
            onDone={() => onOpenChange(false)}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}
