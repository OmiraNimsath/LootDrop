import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useId, useState, type SubmitEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../api/client.ts'
import { createWatch, previewGame, searchGames } from '../api/endpoints.ts'
import { keys } from '../api/queries.ts'
import type { GamePreview } from '../api/types.ts'
import { errorMessage } from '../lib/errors.ts'
import { formatMoney } from '../lib/format.ts'
import { newRulesDraft, rulesFromDraft, type RulesDraft } from '../lib/rules.ts'
import { Dialog } from './Dialog.tsx'
import { GameCover, PriceTag } from './Game.tsx'
import { RulesForm } from './RulesForm.tsx'
import { useToast } from './toast.ts'
import { Button, Chip, FormError, Spinner } from './ui.tsx'

type Mode = 'link' | 'search'

/** Waits until typing pauses before searching, so each key press isn't a request. */
function useDebounced(value: string, delayMs: number): string {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delayMs)
    return () => window.clearTimeout(timer)
  }, [value, delayMs])
  return debounced
}

function FindGame({ initial, onFound }: { initial: string; onFound: (game: GamePreview) => void }) {
  const [mode, setMode] = useState<Mode>('link')
  const [link, setLink] = useState(initial)
  const [text, setText] = useState('')
  const searchText = useDebounced(text.trim(), 400)
  const linkId = useId()
  const searchId = useId()
  const preview = useMutation({ mutationFn: (linkOrId: string) => previewGame(linkOrId), onSuccess: onFound })
  const search = useQuery({
    queryKey: ['search', searchText],
    queryFn: ({ signal }) => searchGames(searchText, signal),
    enabled: mode === 'search' && searchText.length >= 2,
    staleTime: 10 * 60_000,
  })

  // A link passed in (from the landing page) is previewed straight away, once.
  const { mutate } = preview
  useEffect(() => {
    if (initial !== '') mutate(initial)
  }, [initial, mutate])

  const submitLink = (event: SubmitEvent) => {
    event.preventDefault()
    if (link.trim() !== '') preview.mutate(link)
  }

  return (
    <div>
      <div role="group" aria-label="How to find the game" className="mb-4 inline-flex rounded-button bg-raised p-1">
        {(
          [
            ['link', 'Paste a link'],
            ['search', 'Search by name'],
          ] as const
        ).map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={mode === value}
            onClick={() => setMode(value)}
            className={`rounded-md px-3 py-1.5 text-sm font-medium transition ${mode === value ? 'bg-surface text-fg shadow-soft' : 'text-muted hover:text-fg'}`}
          >
            {label}
          </button>
        ))}
      </div>

      {mode === 'link' ? (
        <form onSubmit={submitLink} className="space-y-3">
          <label htmlFor={linkId} className="block text-sm font-medium">
            Steam store link or app ID
          </label>
          <div className="flex gap-2">
            <input
              id={linkId}
              autoFocus
              autoComplete="off"
              value={link}
              onChange={(event) => setLink(event.target.value)}
              placeholder="https://store.steampowered.com/app/1145350/"
              className="h-10 min-w-0 flex-1 rounded-button border border-line-strong bg-surface px-3 text-sm placeholder:text-faint"
            />
            <Button type="submit" busy={preview.isPending} disabled={link.trim() === ''}>
              Find
            </Button>
          </div>
          {preview.isError && <FormError message={errorMessage(preview.error)} />}
        </form>
      ) : (
        <div className="space-y-3">
          <label htmlFor={searchId} className="block text-sm font-medium">
            Game name
          </label>
          <input
            id={searchId}
            type="search"
            autoFocus
            autoComplete="off"
            value={text}
            onChange={(event) => setText(event.target.value)}
            placeholder="Hades, Elden Ring, Stardew Valley…"
            className="h-10 w-full rounded-button border border-line-strong bg-surface px-3 text-sm placeholder:text-faint"
          />
          <div aria-live="polite" className="min-h-6">
            {search.isFetching && <Spinner label="Searching" />}
            {search.isError && <FormError message={errorMessage(search.error)} />}
            {search.data && search.data.length === 0 && !search.isFetching && <p className="text-sm text-muted">No games found. Try another name, or paste the link.</p>}
          </div>
          {search.data && search.data.length > 0 && (
            <ul className="max-h-72 divide-y divide-line overflow-y-auto rounded-card border border-line">
              {search.data.map((item) => (
                <li key={item.storeGameId}>
                  <button
                    type="button"
                    disabled={preview.isPending}
                    onClick={() => preview.mutate(item.storeGameId)}
                    className="flex w-full items-center gap-3 px-3 py-2 text-left hover:bg-raised"
                  >
                    {item.imageUrl ? <img src={item.imageUrl} alt="" className="h-9 w-20 shrink-0 rounded object-cover" referrerPolicy="no-referrer" /> : <span className="h-9 w-20 shrink-0 rounded bg-raised" />}
                    <span className="min-w-0 flex-1 truncate text-sm font-medium">{item.name}</span>
                    {item.price && <span className="num text-sm text-muted">{formatMoney(item.price.currency, item.price.finalMinor)}</span>}
                  </button>
                </li>
              ))}
            </ul>
          )}
          {preview.isPending && <Spinner label="Loading the game" />}
          {preview.isError && <FormError message={errorMessage(preview.error)} />}
        </div>
      )}
    </div>
  )
}

function ChooseRules({ game, onBack, onAdded }: { game: GamePreview; onBack: () => void; onAdded: () => void }) {
  const [draft, setDraft] = useState<RulesDraft>(() => newRulesDraft(game.comingSoon))
  const [problem, setProblem] = useState<string>()
  const client = useQueryClient()
  const toast = useToast()
  const add = useMutation({
    mutationFn: (rules: Parameters<typeof createWatch>[1]) => createWatch(game.storeGameId, rules),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: keys.watches })
      toast(`${game.name} is on your watchlist.`)
      onAdded()
    },
  })

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    const result = rulesFromDraft(draft, game.price?.currency ?? null)
    if ('error' in result) {
      setProblem(result.error)
      return
    }
    setProblem(undefined)
    add.mutate(result.rules)
  }

  const error = add.error
  const alreadyWatching = error instanceof ApiError && error.code === 'ALREADY_WATCHING'

  return (
    <form onSubmit={submit} className="space-y-5">
      <div className="flex gap-3 rounded-card border border-line p-3">
        <GameCover src={game.headerImageUrl} className="w-28 shrink-0 rounded-md sm:w-36" />
        <div className="min-w-0 space-y-1">
          <p className="truncate font-semibold">{game.name}</p>
          <PriceTag price={game.price} free={game.free} comingSoon={game.comingSoon} />
          <div className="flex flex-wrap gap-1.5">
            {game.comingSoon && <Chip tone="accent">Coming soon{game.releaseDateText ? `: ${game.releaseDateText}` : ''}</Chip>}
            <Chip>{game.country} store</Chip>
          </div>
        </div>
      </div>

      <RulesForm draft={draft} onChange={setDraft} currency={game.price?.currency ?? null} currentPriceMinor={game.price?.finalMinor ?? null} comingSoon={game.comingSoon} disabled={add.isPending} />

      <FormError message={problem} />
      {error && (
        <p role="alert" className="rounded-button border border-danger/30 bg-danger/8 px-3 py-2 text-sm text-danger">
          {errorMessage(error)}{' '}
          {alreadyWatching && (
            <Link to="/watchlist" onClick={onAdded} className="font-medium underline">
              See your watchlist
            </Link>
          )}
        </p>
      )}

      <div className="flex flex-wrap justify-end gap-2">
        <Button variant="ghost" onClick={onBack} disabled={add.isPending}>
          Choose another game
        </Button>
        <Button type="submit" busy={add.isPending}>
          Add to watchlist
        </Button>
      </div>
    </form>
  )
}

/** Add a game: find it by link or name, check the preview, choose when to be alerted. */
export function AddGameDialog({ open, onClose, initialLink = '' }: { open: boolean; onClose: () => void; initialLink?: string }) {
  const [game, setGame] = useState<GamePreview | null>(null)

  const close = () => {
    setGame(null)
    onClose()
  }

  return (
    <Dialog open={open} onClose={close} title="Add a game" description={game ? 'Choose when LootDrop should alert you.' : 'Find a game on Steam to watch.'} wide>
      {game ? <ChooseRules game={game} onBack={() => setGame(null)} onAdded={close} /> : <FindGame initial={initialLink} onFound={setGame} />}
    </Dialog>
  )
}
