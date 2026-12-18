import type { TFunction } from 'i18next'
import { toast } from 'sonner'

/**
 * Avisa o operador quando a venda baixou insumo sem saldo suficiente (D-126, regra "avisar e vender").
 * A venda já foi concluída: o aviso é só para repor o estoque.
 */
export function notifyStockWarnings(t: TFunction, warnings: ReadonlyArray<string> | null | undefined) {
  if (!warnings || warnings.length === 0) return
  toast.warning(t('inventory.stockWarning', { items: warnings.join('; ') }), { duration: 10_000 })
}
