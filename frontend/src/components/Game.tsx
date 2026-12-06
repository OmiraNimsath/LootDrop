// How a game's cover and price are shown on cards, previews and the game page.
import type { Price } from '../api/types.ts'
import { formatMoney } from '../lib/format.ts'
import { RadarMark } from './Radar.tsx'
import { DiscountBadge } from './ui.tsx'

/** Steam's header images are 460 x 215. Decorative: the game's name is always shown beside it. */
export function GameCover({ src, className = '' }: { src: string | null; className?: string }) {
  return (
    <div className={`relative aspect-[460/215] overflow-hidden bg-raised ${className}`}>
      {src ? (
        <img src={src} alt="" loading="lazy" decoding="async" className="size-full object-cover" referrerPolicy="no-referrer" />
      ) : (
        <div className="grid size-full place-items-center bg-gradient-to-br from-accent-soft to-raised">
          <RadarMark className="size-10 opacity-70" />
        </div>
      )}
    </div>
  )
}

type PriceTagProps = {
  price: Price | null
  free?: boolean
  comingSoon?: boolean
  size?: 'md' | 'lg'
}

/** The current price, the old one struck through, and the discount as an amber block. */
export function PriceTag({ price, free = false, comingSoon = false, size = 'md' }: PriceTagProps) {
  const big = size === 'lg'
  if (price === null) {
    const text = free ? 'Free to play' : comingSoon ? 'Not released yet' : 'No price in your region'
    return <p className={`${big ? 'text-lg' : 'text-sm'} font-medium ${free ? 'text-success' : 'text-muted'}`}>{text}</p>
  }
  const onSale = price.discountPercent > 0
  return (
    <div className="flex flex-wrap items-center gap-2">
      {onSale && <DiscountBadge percent={price.discountPercent} className={big ? 'text-base' : ''} />}
      <span className={`num font-semibold ${big ? 'text-3xl tracking-tight' : 'text-lg'} ${price.finalMinor === 0 ? 'text-success' : ''}`}>
        {price.finalMinor === 0 ? 'Free' : formatMoney(price.currency, price.finalMinor)}
      </span>
      {onSale && (
        <span className={`num text-faint line-through ${big ? 'text-base' : 'text-sm'}`}>
          <span className="sr-only">was </span>
          {formatMoney(price.currency, price.initialMinor)}
        </span>
      )}
    </div>
  )
}
