import { useMutation } from '@tanstack/react-query'
import { useState, type SubmitEvent } from 'react'
import { Link } from 'react-router'
import { previewGame } from '../api/endpoints.ts'
import { useFreeGames } from '../api/queries.ts'
import type { GamePreview } from '../api/types.ts'
import { FreeGameCard } from '../components/FreeGameCard.tsx'
import { GameCover, PriceTag } from '../components/Game.tsx'
import { RadarIllustration } from '../components/Radar.tsx'
import { Button, Card, Chip, Eyebrow, FormError, LinkButton } from '../components/ui.tsx'
import { errorMessage } from '../lib/errors.ts'
import { useMe } from '../lib/session.ts'
import { useNow } from '../lib/useNow.ts'
import { FreeGameGridSkeleton } from './FreeGames.tsx'

const STEPS = [
  { title: 'Add a game', text: 'Paste a Steam link or search by name. LootDrop shows the price in your region.' },
  { title: 'Choose your rules', text: 'Any discount, at least 50% off, below a price you pick, on release, or free to keep.' },
  { title: 'Get the alert', text: 'LootDrop checks prices every few hours and tells you by email or Discord, once per deal.' },
]

function PreviewCard({ game, signedIn }: { game: GamePreview; signedIn: boolean }) {
  const watchLink = `/watchlist?add=${encodeURIComponent(game.storeGameId)}`
  return (
    <Card className="mt-4 flex animate-rise flex-col overflow-hidden text-left sm:flex-row">
      <GameCover src={game.headerImageUrl} className="sm:w-64 sm:shrink-0" />
      <div className="flex flex-1 flex-col gap-2 p-4">
        <div className="flex flex-wrap gap-2">
          {game.comingSoon && <Chip tone="accent">Coming soon</Chip>}
          {game.price && game.price.discountPercent > 0 && <Chip tone="deal">On sale</Chip>}
        </div>
        <h2 className="font-semibold">{game.name}</h2>
        <PriceTag price={game.price} free={game.free} comingSoon={game.comingSoon} />
        <p className="text-xs text-muted">Price in the {game.country} Steam store.</p>
        <div className="mt-auto flex flex-wrap gap-2 pt-2">
          <LinkButton to={signedIn ? watchLink : `/register?next=${encodeURIComponent(watchLink)}`} size="sm">
            {signedIn ? 'Watch this game' : 'Create a free account to watch it'}
          </LinkButton>
          <a href={game.storeUrl} target="_blank" rel="noreferrer" className="inline-flex h-8 items-center rounded-button px-3 text-sm text-muted hover:bg-raised hover:text-fg">
            Open on Steam
          </a>
        </div>
      </div>
    </Card>
  )
}

function PasteLink({ signedIn }: { signedIn: boolean }) {
  const [link, setLink] = useState('')
  const preview = useMutation({ mutationFn: (text: string) => previewGame(text) })

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    if (link.trim() !== '') preview.mutate(link)
  }

  return (
    <div className="mx-auto mt-8 w-full max-w-2xl">
      <form onSubmit={submit} className="flex flex-col gap-2 rounded-card border border-line-strong bg-surface p-2 shadow-soft sm:flex-row">
        <label htmlFor="steam-link" className="sr-only">
          Steam store link or app ID
        </label>
        <input
          id="steam-link"
          type="text"
          inputMode="url"
          autoComplete="off"
          value={link}
          onChange={(event) => setLink(event.target.value)}
          placeholder="Paste a Steam link, like store.steampowered.com/app/1145350"
          className="h-11 min-w-0 flex-1 rounded-button bg-transparent px-3 text-sm placeholder:text-faint"
        />
        <Button type="submit" size="lg" busy={preview.isPending}>
          Check price
        </Button>
      </form>
      <div aria-live="polite">
        {preview.isError && (
          <div className="mt-3">
            <FormError message={errorMessage(preview.error)} />
          </div>
        )}
        {preview.data && <PreviewCard game={preview.data} signedIn={signedIn} />}
      </div>
    </div>
  )
}

function EpicSection() {
  const games = useFreeGames()
  const now = useNow(1000)
  if (games.isError) return null
  return (
    <section aria-labelledby="epic-heading" className="mt-20">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <Eyebrow>This week on Epic</Eyebrow>
          <h2 id="epic-heading" className="mt-2 text-2xl font-semibold tracking-tight">
            Free to keep, for a limited time
          </h2>
        </div>
        <Link to="/free-games" className="rounded text-sm font-medium text-accent hover:underline">
          All free games
        </Link>
      </div>
      {games.isPending ? (
        <FreeGameGridSkeleton />
      ) : games.data.freeNow.length === 0 ? (
        <p className="text-muted">Nothing is free on Epic right now. A new giveaway usually starts on Thursday.</p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {games.data.freeNow.slice(0, 3).map((game) => (
            <FreeGameCard key={`${game.title}-${game.startsAt}`} game={game} upcoming={false} now={now} />
          ))}
        </div>
      )}
    </section>
  )
}

export function LandingPage() {
  const me = useMe()
  const signedIn = Boolean(me.data)

  return (
    <div>
      <section className="relative isolate pt-6 pb-4 text-center sm:pt-12">
        {/* The soft violet glow and radar behind the hero, strongest in the dark theme. */}
        <div aria-hidden="true" className="pointer-events-none absolute inset-x-0 -top-24 -z-10 flex justify-center">
          <div className="size-[34rem] rounded-full bg-accent/10 blur-3xl dark:bg-accent/15" />
        </div>
        <div aria-hidden="true" className="pointer-events-none absolute top-0 left-1/2 -z-10 -translate-x-1/2 opacity-15 dark:opacity-25">
          <RadarIllustration className="size-[22rem] sm:size-[30rem]" />
        </div>
        <div className="animate-rise">
          <Eyebrow>Steam price alerts and Epic free games</Eyebrow>
          <h1 className="mx-auto mt-4 max-w-3xl text-4xl font-semibold tracking-tight text-balance sm:text-6xl">
            Know the moment a game you want gets cheaper.
          </h1>
          <p className="mx-auto mt-5 max-w-xl text-lg text-pretty text-muted">
            LootDrop watches Steam prices in your region and Epic's weekly giveaways, then tells you by email or Discord. No more checking every
            day.
          </p>
        </div>
        <PasteLink signedIn={signedIn} />
        {!signedIn && me.isSuccess && (
          <p className="mt-4 text-sm text-muted">
            Free, no card needed.{' '}
            <Link to="/register" className="rounded font-medium text-accent hover:underline">
              Create an account
            </Link>{' '}
            or{' '}
            <Link to="/signin" className="rounded font-medium text-accent hover:underline">
              sign in
            </Link>
            .
          </p>
        )}
      </section>

      <EpicSection />

      <section aria-labelledby="how-heading" className="mt-20">
        <Eyebrow>How it works</Eyebrow>
        <h2 id="how-heading" className="mt-2 text-2xl font-semibold tracking-tight">
          Three steps, then forget about it
        </h2>
        <ol className="mt-6 grid gap-4 sm:grid-cols-3">
          {STEPS.map((step, index) => (
            <li key={step.title}>
              <Card className="h-full p-5">
                <span className="num grid size-8 place-items-center rounded-full bg-accent-soft text-sm font-semibold text-accent">{index + 1}</span>
                <h3 className="mt-4 font-semibold">{step.title}</h3>
                <p className="mt-1.5 text-sm text-muted">{step.text}</p>
              </Card>
            </li>
          ))}
        </ol>
      </section>
    </div>
  )
}
