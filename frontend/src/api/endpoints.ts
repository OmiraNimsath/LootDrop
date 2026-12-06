// One function per backend endpoint, so pages never build URLs themselves.
import { ApiError, query, request } from './client.ts'
import type {
  Alert,
  FreeGames,
  GamePreview,
  Page,
  PriceHistory,
  PriceRange,
  Profile,
  SearchItem,
  SettingsChange,
  TestNotificationResult,
  Watch,
  WatchRulesInput,
} from './types.ts'

// Accounts

/** The signed-in user, or null when nobody is signed in. */
export async function fetchMe(signal?: AbortSignal): Promise<Profile | null> {
  try {
    return await request<Profile>('/me', { signal })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      return null
    }
    throw error
  }
}

export function signIn(email: string, password: string): Promise<void> {
  return request('/auth/login', { method: 'POST', form: { email, password } })
}

export function register(email: string, password: string, displayName: string): Promise<Profile> {
  return request('/auth/register', { method: 'POST', json: { email, password, displayName } })
}

export function signOut(): Promise<void> {
  return request('/auth/logout', { method: 'POST' })
}

export function updateSettings(change: SettingsChange): Promise<Profile> {
  return request('/me', { method: 'PATCH', json: change })
}

export function deleteAccount(password: string): Promise<void> {
  return request('/me', { method: 'DELETE', json: { password } })
}

export function sendTestNotification(): Promise<TestNotificationResult> {
  return request('/me/test-notification', { method: 'POST' })
}

// Games

/** A link or an app ID, as typed: digits only means an app ID. */
function gameRef(linkOrId: string): { url: string } | { appId: number } {
  const text = linkOrId.trim()
  return /^\d{1,10}$/.test(text) ? { appId: Number(text) } : { url: text }
}

export function previewGame(linkOrId: string, signal?: AbortSignal): Promise<GamePreview> {
  return request('/games/resolve', { method: 'POST', json: gameRef(linkOrId), signal })
}

export async function searchGames(text: string, signal?: AbortSignal): Promise<SearchItem[]> {
  const result = await request<{ items: SearchItem[] }>(`/games/search${query({ q: text })}`, { signal })
  return result.items
}

export function fetchPriceHistory(gameId: number, range: PriceRange, signal?: AbortSignal): Promise<PriceHistory> {
  return request(`/games/${gameId}/prices${query({ range })}`, { signal })
}

// Watchlist

export type WatchSort = 'newest' | 'discount'

export function fetchWatches(params: { page?: number; size?: number; sort?: WatchSort; gameId?: number }, signal?: AbortSignal): Promise<Page<Watch>> {
  return request(`/watches${query(params)}`, { signal })
}

export function createWatch(linkOrId: string, rules: WatchRulesInput): Promise<Watch> {
  return request('/watches', { method: 'POST', json: { game: gameRef(linkOrId), rules } })
}

export function updateWatch(id: number, change: { rules?: WatchRulesInput; paused?: boolean }): Promise<Watch> {
  return request(`/watches/${id}`, { method: 'PATCH', json: change })
}

export function deleteWatch(id: number): Promise<void> {
  return request(`/watches/${id}`, { method: 'DELETE' })
}

// Alerts

export function fetchAlerts(params: { page?: number; size?: number; watchId?: number }, signal?: AbortSignal): Promise<Page<Alert>> {
  return request(`/alerts${query(params)}`, { signal })
}

// Epic

export function fetchFreeGames(signal?: AbortSignal): Promise<FreeGames> {
  return request('/epic/free-games', { signal })
}
