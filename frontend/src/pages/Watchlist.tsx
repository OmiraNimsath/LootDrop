import { useId } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useWatchList } from '../api/queries.ts'
import type { Watch } from '../api/types.ts'
import { AddGameDialog } from '../components/AddGameDialog.tsx'
import { GameCover, PriceTag } from '../components/Game.tsx'
import { EmptyState, ErrorState } from '../components/States.tsx'
import { Button, Card, Chip, PageHeader, Skeleton } from '../components/ui.tsx'
import { timeAgo } from '../lib/format.ts'
import { useNow } from '../lib/useNow.ts'
import { isBelowTarget, isOnSale, matchesFilter, orderWatches, type WatchFilter, type WatchOrder } from '../lib/watchStatus.ts'

const FILTERS: { value: WatchFilter; label: string }[] = [
  { value: 'all', label: 'All' },
  { value: 'sale', label: 'On sale' },
  { value: 'target', label: 'Below target' },
  { value: 'soon', label: 'Coming soon' },
  { value: 'paused', label: 'Paused' },
]

const ORDERS: { value: WatchOrder; label: string }[] = [
  { value: 'sale', label: 'On sale first' },
  { value: 'discount', label: 'Biggest discount' },
  { value: 'newest', label: 'Recently added' },
]

function WatchCard({ watch, now }: { watch: Watch; now: number }) {
  const { game } = watch
  return (
    <Card className={`group relative flex flex-col overflow-hidden transition hover:border-line-strong ${watch.paused ? 'opacity-75' : ''}`}>
      <GameCover src={game.headerImageUrl} />
      <div className="flex flex-1 flex-col gap-2.5 p-4">
        <h2 className="line-clamp-2 font-semibold">
          {/* The link covers the whole card, so anywhere on it opens the game. */}
          <Link to={`/games/${game.id}`} className="rounded after:absolute after:inset-0 after:content-['']">
            {game.name}
          </Link>
        </h2>
        <PriceTag price={watch.price} free={game.free} comingSoon={game.comingSoon} />
        <div className="flex flex-wrap gap-1.5">
          {isOnSale(watch) && <Chip tone="deal">On sale</Chip>}
          {isBelowTarget(watch) && <Chip tone="success">Below target</Chip>}
          {game.comingSoon && <Chip tone="accent">Coming soon</Chip>}
          {watch.paused && <Chip>Paused</Chip>}
        </div>
        <p className="mt-auto pt-1 text-xs text-muted">
          {watch.lastCheckedAt ? (
            <>
              Checked <span className="num">{timeAgo(watch.lastCheckedAt, now)}</span>
            </>
          ) : (
            'Waiting for the first check'
          )}
          <span className="text-faint"> · {watch.countryCode}</span>
        </p>
      </div>
    </Card>
  )
}

function GridSkeleton() {
  return (
    <div aria-busy="true" aria-label="Loading your watchlist" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
      {Array.from({ length: 8 }, (_, index) => (
        <div key={index} className="overflow-hidden rounded-card border border-line">
          <Skeleton className="aspect-[460/215] rounded-none" />
          <div className="space-y-2 p-4">
            <Skeleton className="h-5 w-3/4" />
            <Skeleton className="h-6 w-1/3" />
            <Skeleton className="h-4 w-1/2" />
          </div>
        </div>
      ))}
    </div>
  )
}

export function WatchlistPage() {
  const [params, setParams] = useSearchParams()
  const filter = (FILTERS.find((item) => item.value === params.get('filter'))?.value ?? 'all') as WatchFilter
  const order = (ORDERS.find((item) => item.value === params.get('sort'))?.value ?? 'sale') as WatchOrder
  const adding = params.has('add')
  const watches = useWatchList('newest')
  const now = useNow(30_000)
  const sortId = useId()

  // Filter, sort and the dialog live in the address, so the back button and shared links keep them.
  const update = (changes: Record<string, string | null>) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        for (const [key, value] of Object.entries(changes)) {
          if (value === null) next.delete(key)
          else next.set(key, value)
        }
        return next
      },
      { replace: true },
    )

  const all = watches.data ?? []
  const shown = orderWatches(all.filter((watch) => matchesFilter(watch, filter)), order)

  return (
    <div className="animate-rise">
      <PageHeader
        eyebrow="Your watchlist"
        title="Games you're watching"
        description={all.length > 0 ? `${all.length} ${all.length === 1 ? 'game' : 'games'}. LootDrop checks their prices every few hours.` : undefined}
        actions={<Button onClick={() => update({ add: '' })}>Add game</Button>}
      />

      {watches.isPending ? (
        <GridSkeleton />
      ) : watches.isError ? (
        <ErrorState error={watches.error} onRetry={() => watches.refetch()} />
      ) : all.length === 0 ? (
        <EmptyState title="Your watchlist is empty" action={<Button onClick={() => update({ add: '' })}>Add your first game</Button>}>
          Add a game from Steam and choose when to hear about it: any discount, a price you'd pay, or the day it's released.
        </EmptyState>
      ) : (
        <>
          <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
            <div role="group" aria-label="Show" className="flex flex-wrap gap-1.5">
              {FILTERS.map((item) => (
                <button
                  key={item.value}
                  type="button"
                  aria-pressed={filter === item.value}
                  onClick={() => update({ filter: item.value === 'all' ? null : item.value })}
                  className={`rounded-full border px-3 py-1 text-sm transition ${
                    filter === item.value ? 'border-accent bg-accent-soft font-medium text-accent' : 'border-line-strong text-muted hover:text-fg'
                  }`}
                >
                  {item.label}
                </button>
              ))}
            </div>
            <div className="flex items-center gap-2">
              <label htmlFor={sortId} className="text-sm text-muted">
                Sort
              </label>
              <select
                id={sortId}
                value={order}
                onChange={(event) => update({ sort: event.target.value === 'sale' ? null : event.target.value })}
                className="h-9 rounded-button border border-line-strong bg-surface px-2 text-sm"
              >
                {ORDERS.map((item) => (
                  <option key={item.value} value={item.value}>
                    {item.label}
                  </option>
                ))}
              </select>
            </div>
          </div>
          {shown.length === 0 ? (
            <p className="rounded-card border border-dashed border-line-strong px-6 py-10 text-center text-muted">No games match this filter right now.</p>
          ) : (
            <ul aria-label="Your games" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
              {shown.map((watch) => (
                <li key={watch.id}>
                  <WatchCard watch={watch} now={now} />
                </li>
              ))}
            </ul>
          )}
        </>
      )}

      <AddGameDialog open={adding} initialLink={params.get('add') ?? ''} onClose={() => update({ add: null })} />
    </div>
  )
}
