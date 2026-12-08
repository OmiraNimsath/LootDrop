// TanStack Query hooks: each caches one kind of data under a key, shares it between the pages that
// show it, and refetches it when it is older than its staleTime. Mutations invalidate these keys.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { fetchAlerts, fetchFreeGames, fetchPriceHistory, fetchWatches, type WatchSort } from './endpoints.ts'
import type { PriceRange } from './types.ts'

export const keys = {
  freeGames: ['epic', 'free-games'] as const,
  watches: ['watches'] as const,
  watchList: (sort: WatchSort) => ['watches', 'list', sort] as const,
  watchForGame: (gameId: number) => ['watches', 'game', gameId] as const,
  prices: (gameId: number, range: PriceRange) => ['prices', gameId, range] as const,
  alerts: ['alerts'] as const,
  alertPage: (page: number, watchId?: number) => ['alerts', watchId ?? 'all', page] as const,
}

export function useFreeGames() {
  return useQuery({ queryKey: keys.freeGames, queryFn: ({ signal }) => fetchFreeGames(signal), staleTime: 10 * 60_000 })
}

/**
 * The whole watchlist (at most 200 games, so two pages of 100), sorted by the backend. Filters
 * and the "on sale first" order then work instantly in the browser.
 */
export function useWatchList(sort: WatchSort) {
  return useQuery({
    queryKey: keys.watchList(sort),
    queryFn: async ({ signal }) => {
      const first = await fetchWatches({ sort, size: 100 }, signal)
      if (first.totalPages <= 1) return first.items
      const second = await fetchWatches({ sort, size: 100, page: 1 }, signal)
      return [...first.items, ...second.items]
    },
    placeholderData: keepPreviousData,
    staleTime: 60_000,
  })
}

/** The user's watch of a game, for the game page; null if the game isn't on their watchlist. */
export function useWatchForGame(gameId: number) {
  return useQuery({
    queryKey: keys.watchForGame(gameId),
    queryFn: async ({ signal }) => (await fetchWatches({ gameId, size: 1 }, signal)).items[0] ?? null,
    staleTime: 60_000,
  })
}

export function usePriceHistory(gameId: number, range: PriceRange) {
  return useQuery({
    queryKey: keys.prices(gameId, range),
    queryFn: ({ signal }) => fetchPriceHistory(gameId, range, signal),
    placeholderData: keepPreviousData,
    staleTime: 5 * 60_000,
  })
}

export function useAlerts(page: number, watchId?: number, size = 20) {
  return useQuery({
    queryKey: keys.alertPage(page, watchId),
    queryFn: ({ signal }) => fetchAlerts({ page, size, watchId }, signal),
    placeholderData: keepPreviousData,
    staleTime: 30_000,
  })
}
