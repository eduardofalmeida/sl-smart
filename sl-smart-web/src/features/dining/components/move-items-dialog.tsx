import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { formatMoney } from '@/lib/format'
import type { DiningTable, Tab } from '../api/dining-api'

/** Move os itens selecionados para outra comanda aberta, da mesma mesa ou de outra (D-125). */
export function MoveItemsDialog({
  open,
  onOpenChange,
  tab,
  count,
  tables,
  pending,
  onMove,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  tab: Tab
  count: number
  tables: DiningTable[] | undefined
  pending: boolean
  onMove: (targetTabId: string) => void
}) {
  const { t } = useTranslation()
  // Comandas da mesma mesa primeiro: é o caso mais comum (separar a conta de quem está junto).
  const groups = (tables ?? [])
    .filter((table) => table.active && (table.openTabs ?? []).some((other) => other.id !== tab.id))
    .sort((a, b) => Number(b.id === tab.tableId) - Number(a.id === tab.tableId))
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent sheetOnCompact>
        <DialogHeader>
          <DialogTitle>{t('dining.move.title')}</DialogTitle>
          <DialogDescription>{t('dining.move.description', { count, number: tab.number })}</DialogDescription>
        </DialogHeader>
        {groups.length === 0 ? <p className="text-sm text-muted-foreground">{t('dining.move.empty')}</p> : null}
        {groups.map((table) => (
          <section key={table.id} className="grid gap-2" aria-label={table.name}>
            <h3 className="text-sm font-medium">{table.name}</h3>
            {(table.openTabs ?? []).filter((other) => other.id !== tab.id).map((other) => (
              <Button
                key={other.id}
                type="button"
                variant="outline"
                className="h-auto justify-between py-3"
                disabled={pending || other.status !== 'OPEN'}
                onClick={() => onMove(other.id)}
              >
                <span className="text-left">
                  <span className="block font-medium">{other.guestName || other.number}</span>
                  <span className="text-xs font-normal text-muted-foreground">{other.number}</span>
                </span>
                <span className="tabular-nums">{formatMoney(other.total)}</span>
              </Button>
            ))}
          </section>
        ))}
      </DialogContent>
    </Dialog>
  )
}
