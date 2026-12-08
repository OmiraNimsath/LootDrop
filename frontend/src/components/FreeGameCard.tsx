import type { FreeGame } from '../api/types.ts'
import { countdown, formatDateTime, formatMoney } from '../lib/format.ts'
import { GameCover } from './Game.tsx'
import { Card, Chip } from './ui.tsx'

/** One of Epic's free games: "Free now" counts down to the end, "Coming next" to the start. */
export function FreeGameCard({ game, upcoming, now }: { game: FreeGame; upcoming: boolean; now: number }) {
  const until = upcoming ? game.startsAt : game.endsAt
  return (
    <Card className="flex flex-col overflow-hidden">
      <GameCover src={game.imageUrl} className="aspect-video" />
      <div className="flex flex-1 flex-col gap-3 p-4">
        <div className="flex flex-wrap items-center gap-2">
          {upcoming ? <Chip tone="accent">Coming next</Chip> : <Chip tone="success">Free now</Chip>}
          {game.teaser && <Chip>Mystery game</Chip>}
        </div>
        <h3 className="font-semibold text-balance">{game.title}</h3>
        {game.normalPrice && (
          <p className="text-sm text-muted">
            Usually <span className="num">{formatMoney(game.normalPrice.currency, game.normalPrice.amountMinor)}</span>
          </p>
        )}
        <div className="mt-auto flex items-end justify-between gap-3 border-t border-line pt-3">
          <p className="text-sm">
            <span className="block text-xs text-muted">{upcoming ? 'Starts in' : 'Ends in'}</span>
            <time dateTime={until} title={formatDateTime(until)} className="num font-medium">
              {countdown(until, now)}
            </time>
          </p>
          {!game.teaser && (
            <a href={game.storeUrl} target="_blank" rel="noreferrer" className="rounded text-sm font-medium text-accent hover:underline">
              {upcoming ? 'View on Epic' : 'Claim on Epic'}
              <span className="sr-only"> (opens the Epic Games Store)</span>
            </a>
          )}
        </div>
      </div>
    </Card>
  )
}
