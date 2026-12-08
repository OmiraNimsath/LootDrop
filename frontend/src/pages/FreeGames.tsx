import { useFreeGames } from '../api/queries.ts'
import { FreeGameCard } from '../components/FreeGameCard.tsx'
import { EmptyState, ErrorState } from '../components/States.tsx'
import { PageHeader, Skeleton } from '../components/ui.tsx'
import { timeAgo } from '../lib/format.ts'
import { useNow } from '../lib/useNow.ts'

export function FreeGameGridSkeleton({ count = 3 }: { count?: number }) {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {Array.from({ length: count }, (_, index) => (
        <Skeleton key={index} className="h-80 rounded-card" />
      ))}
    </div>
  )
}

export function FreeGamesPage() {
  const games = useFreeGames()
  const now = useNow(1000)

  return (
    <div className="animate-rise">
      <PageHeader
        eyebrow="Epic Games Store"
        title="Free games"
        description="Epic gives away games every week. Claim one before its offer ends and it is yours to keep."
      />
      {games.isPending ? (
        <FreeGameGridSkeleton />
      ) : games.isError ? (
        <ErrorState error={games.error} onRetry={() => games.refetch()} />
      ) : (
        <div className="space-y-10">
          <section aria-labelledby="free-now">
            <h2 id="free-now" className="mb-4 text-lg font-semibold">
              Free now
            </h2>
            {games.data.freeNow.length === 0 ? (
              <EmptyState title="Nothing free right now">Epic usually starts a new giveaway on Thursday. Check back soon.</EmptyState>
            ) : (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {games.data.freeNow.map((game) => (
                  <FreeGameCard key={`${game.title}-${game.startsAt}`} game={game} upcoming={false} now={now} />
                ))}
              </div>
            )}
          </section>
          <section aria-labelledby="coming-next">
            <h2 id="coming-next" className="mb-4 text-lg font-semibold">
              Coming next
            </h2>
            {games.data.comingNext.length === 0 ? (
              <p className="text-muted">Epic hasn't announced the next free games yet.</p>
            ) : (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {games.data.comingNext.map((game) => (
                  <FreeGameCard key={`${game.title}-${game.startsAt}`} game={game} upcoming now={now} />
                ))}
              </div>
            )}
          </section>
          {games.data.checkedAt && (
            <p className="text-sm text-muted">
              Epic's list was checked <span className="num">{timeAgo(games.data.checkedAt, now)}</span>. Turn on Epic alerts in settings to get an
              email or a Discord post when a new game is free.
            </p>
          )}
        </div>
      )}
    </div>
  )
}
