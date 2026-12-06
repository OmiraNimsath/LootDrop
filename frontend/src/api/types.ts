// The shapes the backend sends, matching its Java records. Instants are ISO-8601 strings and
// money is in minor units (cents) with its currency, so no rounding happens on the way.

export type Price = {
  currency: string
  initialMinor: number
  finalMinor: number
  discountPercent: number
}

export type Profile = {
  email: string
  displayName: string
  countryCode: string
  emailAlerts: boolean
  epicAlerts: boolean
  discordWebhookConfigured: boolean
  createdAt: string
}

export type SettingsChange = Partial<{
  displayName: string
  countryCode: string
  emailAlerts: boolean
  epicAlerts: boolean
  /** An empty string removes the saved webhook. */
  discordWebhookUrl: string
}>

export type GamePreview = {
  store: string
  storeGameId: string
  name: string
  type: string
  headerImageUrl: string | null
  storeUrl: string
  free: boolean
  comingSoon: boolean
  releaseDateText: string | null
  price: Price | null
  country: string
}

export type SearchItem = {
  store: string
  storeGameId: string
  name: string
  imageUrl: string | null
  price: Price | null
}

export type PricePoint = { recordedAt: string; price: Price | null }

export type PriceRange = '30d' | '90d' | '1y' | 'all'

export type PriceHistory = {
  gameId: number
  countryCode: string
  range: PriceRange
  points: PricePoint[]
  lowest: PricePoint | null
  lastCheckedAt: string | null
}

export type WatchRules = {
  anyDiscount: boolean
  minDiscountPercent: number | null
  targetPriceMinor: number | null
  /** The currency of targetPriceMinor; null when there is no target. */
  targetCurrency: string | null
  onRelease: boolean
  freeToKeep: boolean
}

export type WatchRulesInput = {
  anyDiscount?: boolean
  minDiscountPercent?: number | null
  targetPriceMinor?: number | null
  onRelease?: boolean
  freeToKeep?: boolean
}

export type GameSummary = {
  id: number
  store: string
  storeGameId: string
  name: string
  headerImageUrl: string | null
  storeUrl: string
  free: boolean
  comingSoon: boolean
  releaseDateText: string | null
}

export type Watch = {
  id: number
  game: GameSummary
  countryCode: string
  price: Price | null
  lastCheckedAt: string | null
  rules: WatchRules
  paused: boolean
  createdAt: string
}

export type Page<T> = {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export type AlertType = 'DISCOUNT_STARTED' | 'TARGET_REACHED' | 'FREE_TO_KEEP' | 'RELEASED' | 'EPIC_FREE_GAME'

export type Delivery = {
  channel: 'EMAIL' | 'DISCORD'
  status: 'PENDING' | 'SENT' | 'FAILED'
  attempts: number
  sentAt: string | null
  /** What went wrong, in words for the user; null if nothing did. */
  problem: string | null
}

export type Alert = {
  id: number
  type: AlertType
  title: string
  text: string
  details: { label: string; value: string }[]
  gameId: number | null
  gameName: string
  imageUrl: string | null
  storeUrl: string | null
  link: string | null
  createdAt: string
  deliveries: Delivery[]
}

export type TestNotificationResult = {
  results: { channel: 'EMAIL' | 'DISCORD'; sent: boolean; problem: string | null }[]
}

export type FreeGame = {
  title: string
  imageUrl: string | null
  storeUrl: string
  normalPrice: { currency: string; amountMinor: number } | null
  startsAt: string
  endsAt: string
  /** A "mystery game": shown, but Epic hasn't said which game it is. */
  teaser: boolean
}

export type FreeGames = {
  freeNow: FreeGame[]
  comingNext: FreeGame[]
  /** When Epic's list was last read; null if never. */
  checkedAt: string | null
}
