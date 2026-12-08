import { describe, expect, it } from 'vitest'
import type { Watch } from '../api/types.ts'
import { chartRows } from './chartRows.ts'
import { countdown, formatMoney, parseMoney, timeAgo } from './format.ts'
import { draftFromRules, newRulesDraft, rulesFromDraft } from './rules.ts'
import { safeNext } from './session.ts'
import { isBelowTarget, matchesFilter, orderWatches } from './watchStatus.ts'

describe('format', () => {
  it('writes money with each currency’s own decimals', () => {
    expect(formatMoney('USD', 1499)).toBe('$14.99')
    expect(formatMoney('JPY', 1500)).toBe('¥1,500')
    // Some currencies are written with a (non-breaking) space after the symbol.
    expect(formatMoney('LKR', 450000)).toMatch(/^Rs.?4,500[.]00$/u)
    expect(formatMoney('XYZ', 1500)).toMatch(/^XYZ.15[.]00$/u)
  })

  it('reads a typed price into minor units, refusing anything else', () => {
    expect(parseMoney('12.5', 'USD')).toBe(1250)
    expect(parseMoney('$9.99', 'USD')).toBe(999)
    expect(parseMoney('1,500', 'JPY')).toBe(1500)
    expect(parseMoney('12', 'USD')).toBe(1200)
    expect(parseMoney('1.999', 'USD')).toBeNull()
    expect(parseMoney('cheap', 'USD')).toBeNull()
    expect(parseMoney('', 'USD')).toBeNull()
  })

  it('says how long ago, briefly', () => {
    const now = Date.parse('2026-12-06T12:00:00Z')
    expect(timeAgo('2026-12-06T11:59:30Z', now)).toBe('just now')
    expect(timeAgo('2026-12-06T11:48:00Z', now)).toBe('12 min ago')
    expect(timeAgo('2026-12-06T09:00:00Z', now)).toBe('3 h ago')
    expect(timeAgo('2026-12-01T12:00:00Z', now)).toBe('5 d ago')
  })

  it('counts down with fixed-width parts', () => {
    const now = Date.parse('2026-12-06T12:00:00Z')
    expect(countdown('2026-12-08T16:13:00Z', now)).toBe('2d 04h 13m')
    expect(countdown('2026-12-06T16:13:09Z', now)).toBe('04h 13m 09s')
    expect(countdown('2026-12-06T12:05:03Z', now)).toBe('05m 03s')
    expect(countdown('2026-12-06T11:00:00Z', now)).toBe('0s')
  })
})

describe('rules', () => {
  it('turns the form into the rules the API takes', () => {
    const draft = { ...newRulesDraft(false), discount: 'min' as const, minPercent: '40', target: true, targetText: '9.99' }
    expect(rulesFromDraft(draft, 'USD')).toEqual({
      rules: { anyDiscount: false, minDiscountPercent: 40, targetPriceMinor: 999, onRelease: false, freeToKeep: true },
    })
  })

  it('explains what is wrong instead of sending it', () => {
    const none = { ...newRulesDraft(false), discount: 'none' as const, freeToKeep: false }
    expect(rulesFromDraft(none, 'USD')).toEqual({ error: expect.stringContaining('at least one rule') })
    expect(rulesFromDraft({ ...newRulesDraft(false), discount: 'min', minPercent: '0' }, 'USD')).toEqual({ error: expect.stringContaining('between 1 and 100') })
    expect(rulesFromDraft({ ...newRulesDraft(false), target: true, targetText: 'abc' }, 'USD')).toEqual({ error: expect.stringContaining('USD') })
    expect(rulesFromDraft({ ...newRulesDraft(false), target: true, targetText: '5' }, null)).toEqual({ error: expect.stringContaining('no price') })
  })

  it('reads saved rules back into the form', () => {
    const draft = draftFromRules({ anyDiscount: false, minDiscountPercent: 30, targetPriceMinor: 1500, targetCurrency: 'USD', onRelease: true, freeToKeep: false })
    expect(draft).toEqual({ discount: 'min', minPercent: '30', target: true, targetText: '15.00', onRelease: true, freeToKeep: false })
  })
})

describe('safeNext', () => {
  it('only follows paths on this site', () => {
    expect(safeNext('/games/4')).toBe('/games/4')
    expect(safeNext('//evil.example/x')).toBe('/watchlist')
    expect(safeNext('/\\evil.example')).toBe('/watchlist')
    expect(safeNext('https://evil.example')).toBe('/watchlist')
    expect(safeNext(null)).toBe('/watchlist')
  })
})

function watch(id: number, discount: number | null, extra: Partial<Watch> = {}): Watch {
  return {
    id,
    game: { id, store: 'STEAM', storeGameId: String(id), name: `Game ${id}`, headerImageUrl: null, storeUrl: '', free: false, comingSoon: false, releaseDateText: null },
    countryCode: 'LK',
    price: discount === null ? null : { currency: 'USD', initialMinor: 2000, finalMinor: 2000 - discount * 20, discountPercent: discount },
    lastCheckedAt: null,
    rules: { anyDiscount: true, minDiscountPercent: null, targetPriceMinor: null, targetCurrency: null, onRelease: false, freeToKeep: false },
    paused: false,
    createdAt: '2026-12-01T00:00:00Z',
    ...extra,
  }
}

describe('watch status', () => {
  const newestFirst = [watch(1, 0), watch(2, 50), watch(3, null), watch(4, 20)]

  it('orders on sale first, by biggest discount, or as added', () => {
    expect(orderWatches(newestFirst, 'sale').map((w) => w.id)).toEqual([2, 4, 1, 3])
    expect(orderWatches(newestFirst, 'discount').map((w) => w.id)).toEqual([2, 4, 1, 3])
    expect(orderWatches(newestFirst, 'newest').map((w) => w.id)).toEqual([1, 2, 3, 4])
  })

  it('is below target only in the target’s own currency', () => {
    const rules = { ...newestFirst[0].rules, targetPriceMinor: 1500, targetCurrency: 'USD' }
    expect(isBelowTarget(watch(5, 50, { rules }))).toBe(true)
    expect(isBelowTarget(watch(6, 10, { rules }))).toBe(false)
    expect(isBelowTarget(watch(7, 50, { rules: { ...rules, targetCurrency: 'EUR' } }))).toBe(false)
  })

  it('filters', () => {
    expect(newestFirst.filter((w) => matchesFilter(w, 'sale')).map((w) => w.id)).toEqual([2, 4])
    expect(matchesFilter(watch(8, 0, { paused: true }), 'paused')).toBe(true)
  })
})

describe('chartRows', () => {
  it('draws only the current currency and carries the last price on to now', () => {
    const rows = chartRows(
      {
        gameId: 1,
        countryCode: 'LK',
        range: '90d',
        lowest: null,
        lastCheckedAt: null,
        points: [
          { recordedAt: '2026-11-01T00:00:00Z', price: { currency: 'EUR', initialMinor: 1000, finalMinor: 1000, discountPercent: 0 } },
          { recordedAt: '2026-11-10T00:00:00Z', price: { currency: 'USD', initialMinor: 2000, finalMinor: 1000, discountPercent: 50 } },
          { recordedAt: '2026-11-20T00:00:00Z', price: null },
        ],
      },
      'USD',
      Date.parse('2026-12-01T00:00:00Z'),
    )
    expect(rows).toEqual([
      { time: Date.parse('2026-11-01T00:00:00Z'), final: null, original: null },
      { time: Date.parse('2026-11-10T00:00:00Z'), final: 10, original: 20 },
      { time: Date.parse('2026-11-20T00:00:00Z'), final: null, original: null },
      { time: Date.parse('2026-12-01T00:00:00Z'), final: null, original: null },
    ])
  })
})
