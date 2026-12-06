// How numbers, money and times are written everywhere in the app. Fixed to English so the
// interface reads the same for everyone, and tests don't depend on the computer's language.

const LOCALE = 'en-US'

/** Decimal places a currency uses: 2 for USD, 0 for JPY. */
export function fractionDigits(currency: string): number {
  try {
    return new Intl.NumberFormat(LOCALE, { style: 'currency', currency }).resolvedOptions().maximumFractionDigits ?? 2
  } catch {
    return 2
  }
}

/** For example "$14.99" or "LKR 4,500.00". Amounts arrive in minor units (cents). */
export function formatMoney(currency: string, minor: number): string {
  const digits = fractionDigits(currency)
  const amount = minor / 10 ** digits
  try {
    return new Intl.NumberFormat(LOCALE, {
      style: 'currency',
      currency,
      currencyDisplay: 'narrowSymbol',
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    }).format(amount)
  } catch {
    return `${currency} ${amount.toFixed(digits)}`
  }
}

/** A price typed by a person ("12.5") in minor units (1250); null if it isn't a price. */
export function parseMoney(text: string, currency: string): number | null {
  const cleaned = text.trim().replace(/[,\s]/g, '').replace(/^[^\d.]+/, '')
  if (!/^\d+(\.\d*)?$/.test(cleaned)) {
    return null
  }
  const digits = fractionDigits(currency)
  const [whole, fraction = ''] = cleaned.split('.')
  if (fraction.length > digits) {
    return null
  }
  return Number(whole) * 10 ** digits + Number(fraction.padEnd(digits, '0') || '0')
}

/** Minor units as an editable amount: 1250 becomes "12.50". */
export function minorToInput(currency: string, minor: number): string {
  const digits = fractionDigits(currency)
  return (minor / 10 ** digits).toFixed(digits)
}

/** "just now", "12 min ago", "3 h ago", "5 d ago": short, for card footers. */
export function timeAgo(iso: string, now: number = Date.now()): string {
  const seconds = Math.max(0, Math.round((now - Date.parse(iso)) / 1000))
  if (seconds < 60) return 'just now'
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes} min ago`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} h ago`
  const days = Math.floor(hours / 24)
  if (days < 60) return `${days} d ago`
  return `on ${formatDate(iso)}`
}

/** "11 Dec 2026" */
export function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

/** "11 Dec, 16:00" in the person's own time zone. */
export function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
}

/** Time left until `iso`, such as "2d 04h 13m" or "04h 13m 09s"; "0s" once it has passed. */
export function countdown(iso: string, now: number = Date.now()): string {
  let seconds = Math.max(0, Math.floor((Date.parse(iso) - now) / 1000))
  const days = Math.floor(seconds / 86_400)
  seconds -= days * 86_400
  const hours = Math.floor(seconds / 3600)
  seconds -= hours * 3600
  const minutes = Math.floor(seconds / 60)
  seconds -= minutes * 60
  const pad = (value: number) => String(value).padStart(2, '0')
  if (days > 0) return `${days}d ${pad(hours)}h ${pad(minutes)}m`
  if (hours > 0) return `${pad(hours)}h ${pad(minutes)}m ${pad(seconds)}s`
  if (minutes > 0) return `${pad(minutes)}m ${pad(seconds)}s`
  return `${seconds}s`
}
