import type { Watch } from '../api/types.ts'

export type WatchFilter = 'all' | 'sale' | 'target' | 'soon' | 'paused'
export type WatchOrder = 'sale' | 'discount' | 'newest'

export function isOnSale(watch: Watch): boolean {
  return (watch.price?.discountPercent ?? 0) > 0
}

/** At or below the target price, compared only in the target's own currency. */
export function isBelowTarget(watch: Watch): boolean {
  const { targetPriceMinor, targetCurrency } = watch.rules
  return watch.price !== null && targetPriceMinor !== null && watch.price.currency === targetCurrency && watch.price.finalMinor <= targetPriceMinor
}

export function matchesFilter(watch: Watch, filter: WatchFilter): boolean {
  switch (filter) {
    case 'all':
      return true
    case 'sale':
      return isOnSale(watch)
    case 'target':
      return isBelowTarget(watch)
    case 'soon':
      return watch.game.comingSoon
    case 'paused':
      return watch.paused
  }
}

/**
 * Orders a watchlist that arrives newest first. Sorting is stable, so ties keep that order:
 * "on sale first" lists sales newest first, then everything else newest first.
 */
export function orderWatches(watches: Watch[], order: WatchOrder): Watch[] {
  const copy = [...watches]
  if (order === 'sale') {
    copy.sort((a, b) => Number(isOnSale(b)) - Number(isOnSale(a)))
  } else if (order === 'discount') {
    copy.sort((a, b) => (b.price?.discountPercent ?? -1) - (a.price?.discountPercent ?? -1))
  }
  return copy
}
