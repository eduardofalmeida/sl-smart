import * as React from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ColumnDef } from '@tanstack/react-table'
import { KeyRound, MoreHorizontal, Pencil, Plus, Power, PowerOff } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { PAGE_SIZE_OPTIONS } from '@/components/data-table/constants'
import { DataTable } from '@/components/data-table/data-table'
import { FilterBar } from '@/components/data-table/filter-bar'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { QueryError } from '@/components/feedback/query-error'
import { PageHeader } from '@/components/layout/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { useCurrentUser } from '@/features/auth/hooks/use-current-user'
import { formatDateTime } from '@/lib/format'
import { userKeys, usersApi, type User, type UserFilters, type UserStatus } from '../api/users-api'
import { ResetPasswordDialog } from '../components/reset-password-dialog'
import { UserFormSheet } from '../components/user-form-sheet'

const ALL = 'ALL'

interface UserActionsProps {
  user: User
  isSelf: boolean
  onEdit: () => void
  onResetPassword: () => void
  onToggle: () => void
}

function UserActions({ user, isSelf, onEdit, onResetPassword, onToggle }: UserActionsProps) {
  const { t } = useTranslation()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon-sm" aria-label={t('common.actionsFor', { name: user.fullName })}>
          <MoreHorizontal aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuItem onSelect={onEdit}>
          <Pencil aria-hidden="true" />
          {t('common.edit')}
        </DropdownMenuItem>
        {!isSelf && (
          <DropdownMenuItem onSelect={onResetPassword}>
            <KeyRound aria-hidden="true" />
            {t('users.resetPassword')}
          </DropdownMenuItem>
        )}
        {!isSelf && (
          <DropdownMenuItem onSelect={onToggle}>
            {user.status === 'ACTIVE' ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
            {user.status === 'ACTIVE' ? t('common.deactivate') : t('common.activate')}
          </DropdownMenuItem>
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function UserStatusBadges({ user }: { user: User }) {
  const { t } = useTranslation()
  return (
    <div className="flex flex-wrap gap-1">
      <Badge variant={user.status === 'ACTIVE' ? 'success' : 'secondary'}>
        {user.status === 'ACTIVE' ? t('common.active') : t('common.inactive')}
      </Badge>
      {user.locked && <Badge variant="destructive">{t('users.locked')}</Badge>}
      {user.mustChangePassword && <Badge variant="warning">{t('users.pendingPasswordChange')}</Badge>}
    </div>
  )
}

export function UsersPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { data: me } = useCurrentUser()
  const [filters, setFilters] = React.useState<UserFilters>({})
  const [page, setPage] = React.useState(0)
  const [size, setSize] = React.useState<number>(PAGE_SIZE_OPTIONS[1])
  const [editing, setEditing] = React.useState<{ user?: User } | null>(null)
  const [resetting, setResetting] = React.useState<User | null>(null)
  const [toggling, setToggling] = React.useState<User | null>(null)

  const pageParams = { page, size }
  const users = useQuery({
    queryKey: userKeys.list(filters, pageParams),
    queryFn: () => usersApi.list(filters, pageParams),
    placeholderData: keepPreviousData,
  })
  const roles = useQuery({ queryKey: userKeys.roles, queryFn: usersApi.roles, staleTime: Infinity })
  const permissions = useQuery({ queryKey: userKeys.permissions, queryFn: usersApi.permissions, staleTime: Infinity })
  const roleName = (code: string) => roles.data?.find((role) => role.code === code)?.name ?? code

  const updateFilters = (patch: Partial<UserFilters>) => {
    setFilters((current) => ({ ...current, ...patch }))
    setPage(0)
  }

  const toggleStatus = async (user: User) => {
    await (user.status === 'ACTIVE' ? usersApi.deactivate(user.id) : usersApi.activate(user.id))
    await queryClient.invalidateQueries({ queryKey: userKeys.all })
    toast.success(user.status === 'ACTIVE' ? t('users.deactivated') : t('users.activated'))
  }

  const actionsFor = (user: User) => (
    <UserActions
      user={user}
      isSelf={user.id === me?.id}
      onEdit={() => setEditing({ user })}
      onResetPassword={() => setResetting(user)}
      onToggle={() => setToggling(user)}
    />
  )

  const columns: ColumnDef<User, unknown>[] = [
    {
      header: t('common.name'),
      accessorKey: 'fullName',
      cell: ({ row }) => (
        <div className="flex flex-col">
          <span className="font-medium">{row.original.fullName}</span>
          <span className="text-xs text-muted-foreground">{row.original.email}</span>
        </div>
      ),
    },
    {
      header: t('users.roles'),
      accessorKey: 'roles',
      cell: ({ row }) => (
        <div className="flex flex-wrap gap-1">
          {row.original.roles.map((code) => (
            <Badge key={code} variant="outline">
              {roleName(code)}
            </Badge>
          ))}
        </div>
      ),
    },
    { header: t('common.status'), accessorKey: 'status', cell: ({ row }) => <UserStatusBadges user={row.original} /> },
    {
      header: t('users.lastLogin'),
      accessorKey: 'lastLoginAt',
      cell: ({ row }) => formatDateTime(row.original.lastLoginAt) || t('users.neverLoggedIn'),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">{t('common.actions')}</span>,
      cell: ({ row }) => <div className="flex justify-end">{actionsFor(row.original)}</div>,
    },
  ]

  const catalogReady = roles.data && permissions.data
  const catalogError = roles.error ?? permissions.error

  return (
    <div className="grid gap-6">
      <PageHeader
        title={t('users.title')}
        description={t('users.description')}
        actions={
          <Button onClick={() => setEditing({})} disabled={!catalogReady}>
            <Plus aria-hidden="true" />
            {t('users.new')}
          </Button>
        }
      />
      <FilterBar
        search={filters.search ?? ''}
        onSearchChange={(search) => updateFilters({ search })}
        searchPlaceholder={t('users.searchPlaceholder')}
        onClear={() => {
          setFilters({})
          setPage(0)
        }}
      >
        <Select
          value={filters.status ?? ALL}
          onValueChange={(value) => updateFilters({ status: value === ALL ? undefined : (value as UserStatus) })}
        >
          <SelectTrigger className="w-40" aria-label={t('common.status')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('users.allStatuses')}</SelectItem>
            <SelectItem value="ACTIVE">{t('common.active')}</SelectItem>
            <SelectItem value="INACTIVE">{t('common.inactive')}</SelectItem>
          </SelectContent>
        </Select>
        <Select value={filters.role ?? ALL} onValueChange={(value) => updateFilters({ role: value === ALL ? undefined : value })}>
          <SelectTrigger className="w-44" aria-label={t('users.role')}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL}>{t('users.allRoles')}</SelectItem>
            {roles.data?.map((role) => (
              <SelectItem key={role.code} value={role.code}>
                {role.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </FilterBar>
      {catalogError && <QueryError error={catalogError} onRetry={() => void Promise.all([roles.refetch(), permissions.refetch()])} />}
      {users.isError ? (
        <QueryError error={users.error} onRetry={() => users.refetch()} retrying={users.isFetching} />
      ) : (
        <DataTable
          columns={columns}
          data={users.data?.content ?? []}
          getRowId={(user) => user.id}
          loading={users.isPending}
          emptyTitle={t('users.empty')}
          pagination={{
            page,
            pageSize: size,
            totalElements: users.data?.totalElements ?? 0,
            onPageChange: setPage,
            onPageSizeChange: (next) => {
              setSize(next)
              setPage(0)
            },
          }}
          renderMobileCard={(user) => (
            <div className="flex items-start justify-between gap-3 p-4">
              <div className="flex min-w-0 flex-col gap-1">
                <span className="truncate font-medium">{user.fullName}</span>
                <span className="truncate text-xs text-muted-foreground">{user.email}</span>
                <span className="text-xs text-muted-foreground">{user.roles.map(roleName).join(', ')}</span>
                <UserStatusBadges user={user} />
              </div>
              {actionsFor(user)}
            </div>
          )}
        />
      )}
      {catalogReady && (
        <UserFormSheet
          open={editing !== null}
          onOpenChange={(open) => !open && setEditing(null)}
          user={editing?.user}
          roles={roles.data}
          permissions={permissions.data}
        />
      )}
      <ResetPasswordDialog user={resetting} onOpenChange={(open) => !open && setResetting(null)} />
      <ConfirmDialog
        open={toggling !== null}
        onOpenChange={(open) => !open && setToggling(null)}
        title={toggling?.status === 'ACTIVE' ? t('users.deactivateTitle') : t('users.activateTitle')}
        description={
          toggling?.status === 'ACTIVE'
            ? t('users.deactivateDescription', { name: toggling.fullName })
            : t('users.activateDescription', { name: toggling?.fullName ?? '' })
        }
        destructive={toggling?.status === 'ACTIVE'}
        confirmLabel={toggling?.status === 'ACTIVE' ? t('common.deactivate') : t('common.activate')}
        onConfirm={() => (toggling ? toggleStatus(toggling) : undefined)}
      />
    </div>
  )
}
