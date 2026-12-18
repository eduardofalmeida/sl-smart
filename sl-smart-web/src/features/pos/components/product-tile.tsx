import { ImageOff } from 'lucide-react'
import { formatMoney } from '@/lib/format'
import { cn } from '@/lib/utils'
import type { StoreItem } from '../api/pos-api'

interface ProductTileProps {
  item: StoreItem
  disabled?: boolean
  onSelect: (item: StoreItem) => void
  /** `kiosk` usa toque e texto maiores. */
  size?: 'default' | 'kiosk'
  /** Reserva o espaço da foto mesmo sem imagem, para a grade ficar alinhada. */
  photoSlot?: boolean
  className?: string
}

/** Produto vendável com foto, nome e preço vigente. Usado no PDV, na comanda e no quiosque. */
export function ProductTile({ item, disabled, onSelect, size = 'default', photoSlot = false, className }: ProductTileProps) {
  const kiosk = size === 'kiosk'
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={() => onSelect(item)}
      className={cn(
        'flex min-w-0 flex-1 flex-col gap-1 overflow-hidden rounded-lg border bg-card text-left hover:border-primary focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none disabled:opacity-50',
        kiosk ? 'min-h-32 p-4' : 'min-h-24 p-3',
        className,
      )}
    >
      {item.thumbnailUrl ? (
        <img
          src={item.thumbnailUrl}
          alt=""
          loading="lazy"
          className={cn('mb-1 w-full rounded-lg object-cover', kiosk ? 'h-28' : 'h-16')}
        />
      ) : photoSlot ? (
        <span aria-hidden="true" className={cn('mb-1 flex w-full items-center justify-center rounded-lg bg-muted text-muted-foreground', kiosk ? 'h-28' : 'h-16')}>
          <ImageOff className="size-5" />
        </span>
      ) : null}
      <span className={cn('font-medium', kiosk ? 'line-clamp-3 text-lg' : 'line-clamp-2 text-sm')}>{item.displayName}</span>
      <span className={cn('mt-auto font-semibold tabular-nums', kiosk ? 'text-xl' : 'text-lg')}>{formatMoney(item.price)}</span>
    </button>
  )
}
