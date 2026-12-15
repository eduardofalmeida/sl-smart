import * as React from 'react'
import { CornerDownLeft, Search } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router-dom'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { cn } from '@/lib/utils'
import type { NavItem } from '@/navigation/nav-items'
import { useNavItems } from '@/navigation/use-nav-items'
import { filterNavItems } from '@/navigation/nav-search'
import { useUiStore } from '@/stores/ui-store'

/**
 * Conteúdo da busca. Fica dentro do DialogContent, que é desmontado ao fechar:
 * assim a consulta e a seleção recomeçam vazias a cada abertura.
 */
function CommandPaletteBody({ onSelect }: { onSelect: (item: NavItem) => void }) {
  const { t } = useTranslation()
  const [query, setQuery] = React.useState('')
  const [activeIndex, setActiveIndex] = React.useState(0)
  const listId = React.useId()

  const items = useNavItems()
  const results = React.useMemo(() => filterNavItems(items, query, (key) => t(key)), [items, query, t])
  const optionId = (index: number) => `${listId}-option-${index}`

  const onKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      setActiveIndex((index) => Math.min(index + 1, results.length - 1))
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      setActiveIndex((index) => Math.max(index - 1, 0))
    } else if (event.key === 'Enter') {
      event.preventDefault()
      const item = results[activeIndex]
      if (item) onSelect(item)
    }
  }

  return (
    <>
      <div className="flex items-center gap-3 border-b px-4">
        <Search className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
        <input
          role="combobox"
          aria-expanded="true"
          aria-controls={listId}
          aria-activedescendant={results.length ? optionId(activeIndex) : undefined}
          aria-label={t('commandPalette.placeholder')}
          value={query}
          onChange={(event) => {
            setQuery(event.target.value)
            setActiveIndex(0)
          }}
          onKeyDown={onKeyDown}
          placeholder={t('commandPalette.placeholder')}
          className="h-14 flex-1 bg-transparent text-base outline-none placeholder:text-muted-foreground"
        />
        <kbd className="hidden rounded border bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground sm:inline">
          ESC
        </kbd>
      </div>
      <div className="max-h-80 overflow-y-auto p-2">
        {results.length === 0 ? (
          <p className="px-3 py-8 text-center text-sm text-muted-foreground">{t('common.noResults')}</p>
        ) : (
          <>
            <p className="px-3 pt-1 pb-2 text-xs font-medium text-muted-foreground">{t('commandPalette.groupNavigation')}</p>
            <ul id={listId} role="listbox" aria-label={t('commandPalette.groupNavigation')}>
              {results.map((item, index) => {
                const Icon = item.icon
                const active = index === activeIndex
                return (
                  <li
                    key={item.to}
                    id={optionId(index)}
                    role="option"
                    aria-selected={active}
                    onMouseEnter={() => setActiveIndex(index)}
                    onClick={() => onSelect(item)}
                    onKeyDown={(event) => event.key === 'Enter' && onSelect(item)}
                    className={cn(
                      'flex cursor-pointer items-center gap-3 rounded-lg px-3 py-2.5 text-sm',
                      active && 'bg-accent text-accent-foreground',
                    )}
                  >
                    <Icon className="size-4 text-muted-foreground" aria-hidden="true" />
                    <span className="flex-1">{t(item.labelKey)}</span>
                    {active && <CornerDownLeft className="size-3.5 text-muted-foreground" aria-hidden="true" />}
                  </li>
                )
              })}
            </ul>
          </>
        )}
      </div>
    </>
  )
}

export function CommandPalette() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const open = useUiStore((state) => state.commandPaletteOpen)
  const setOpen = useUiStore((state) => state.setCommandPaletteOpen)

  const select = (item: NavItem) => {
    setOpen(false)
    navigate(item.to)
  }

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogContent hideClose className="top-[15vh] max-w-xl translate-y-0 gap-0 overflow-hidden p-0">
        <DialogTitle className="sr-only">{t('commandPalette.title')}</DialogTitle>
        <DialogDescription className="sr-only">{t('commandPalette.placeholder')}</DialogDescription>
        <CommandPaletteBody onSelect={select} />
      </DialogContent>
    </Dialog>
  )
}
