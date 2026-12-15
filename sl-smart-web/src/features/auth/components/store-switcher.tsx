import { useQueryClient } from '@tanstack/react-query'
import { Store } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { cn } from '@/lib/utils'
import { useSessionStore } from '@/stores/session-store'
import { authKeys } from '../api/auth-api'
import { useCurrentUser } from '../hooks/use-current-user'

/** Loja ativa (header X-Store-Id). Somente lojas acessíveis e ativas, conforme o servidor. */
export function StoreSwitcher({ className }: { className?: string }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const { data: user } = useCurrentUser()
  const activeStoreId = useSessionStore((state) => state.activeStoreId)
  const setActiveStore = useSessionStore((state) => state.setActiveStore)
  const stores = user?.stores ?? []

  if (stores.length === 0) return null

  const handleChange = (storeId: string) => {
    setActiveStore(storeId)
    void queryClient.invalidateQueries({ predicate: (query) => query.queryKey[0] !== authKeys.me[0] })
  }

  return (
    <Select value={activeStoreId ?? undefined} onValueChange={handleChange} disabled={stores.length === 1}>
      <SelectTrigger className={cn('h-11 w-auto min-w-0 max-w-full gap-2 sm:h-10 sm:max-w-56', className)} aria-label={t('auth.activeStore')}>
        <Store className="size-4 text-muted-foreground" aria-hidden="true" />
        <SelectValue placeholder={t('auth.selectStore')} />
      </SelectTrigger>
      <SelectContent>
        {stores.map((store) => (
          <SelectItem key={store.id} value={store.id}>
            {store.name}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}
