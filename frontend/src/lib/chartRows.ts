import type { PriceHistory } from '../api/types.ts'
import { fractionDigits } from './format.ts'

export type ChartRow = { time: number; final: number | null; original: number | null }

/**
 * Chart rows in the current currency. Points in another currency (the store changed it) or
 * without a price become gaps. The last price is carried on to `until`, so the line reaches today.
 */
export function chartRows(history: PriceHistory, currency: string, until: number): ChartRow[] {
  const scale = 10 ** fractionDigits(currency)
  const rows: ChartRow[] = history.points.map((point) => {
    const price = point.price !== null && point.price.currency === currency ? point.price : null
    return {
      time: Date.parse(point.recordedAt),
      final: price === null ? null : price.finalMinor / scale,
      original: price === null ? null : price.initialMinor / scale,
    }
  })
  const last = rows.at(-1)
  if (last !== undefined && until > last.time) {
    rows.push({ ...last, time: until })
  }
  return rows
}
