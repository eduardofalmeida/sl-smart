import { useQueryClient } from '@tanstack/react-query'
import { KeyRound, LogOut } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { authApi } from '../api/auth-api'
import { useCurrentUser } from '../hooks/use-current-user'
import { changePasswordPathFor, LOGIN_PATH } from '../paths'

function initials(name: string): string {
  const parts = name.trim().split(/\s+/)
  return ((parts[0]?.[0] ?? '') + (parts.length > 1 ? (parts.at(-1)?.[0] ?? '') : '')).toUpperCase()
}

export function UserMenu() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const { data: user } = useCurrentUser()

  if (!user) return null

  const handleLogout = async () => {
    try {
      await authApi.logout()
    } catch {
      toast.warning(t('auth.logoutOffline'))
    } finally {
      queryClient.clear()
      navigate(LOGIN_PATH, { replace: true })
    }
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" aria-label={t('auth.userMenu', { name: user.fullName })}>
          <span className="flex size-8 items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary">
            {initials(user.fullName)}
          </span>
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-64">
        <DropdownMenuLabel className="flex flex-col gap-0.5">
          <span className="truncate">{user.fullName}</span>
          <span className="truncate text-xs font-normal text-muted-foreground">{user.email}</span>
          {user.roles.length > 0 ? (
            <span className="truncate text-xs font-normal text-muted-foreground">
              {user.roles.map((code) => t(`auth.roles.${code}`, { defaultValue: code })).join(', ')}
            </span>
          ) : null}
          <span className="truncate text-xs font-normal text-muted-foreground">
            {user.tenant?.tradeName ?? t('auth.platformAdmin')}
          </span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={() => navigate(changePasswordPathFor(location))}>
          <KeyRound aria-hidden="true" />
          {t('auth.changePasswordTitle')}
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => void handleLogout()}>
          <LogOut aria-hidden="true" />
          {t('auth.signOut')}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
