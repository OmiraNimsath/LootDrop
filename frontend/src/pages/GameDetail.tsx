import { useMutation, useQueryClient } from '@tanstack/react-query'
import { lazy, Suspense, useState, type SubmitEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { deleteWatch, updateWatch } from '../api/endpoints.ts'
import { keys, useAlerts, usePriceHistory, useWatchForGame } from '../api/queries.ts'
import type { PriceHistory, PriceRange, Watch, WatchRulesInput } from '../api/types.ts'
import { AlertList } from '../components/AlertList.tsx'
import { Dialog } from '../components/Dialog.tsx'
import { PriceTag } from '../components/Game.tsx'
import { NotFoundPage } from '../components/Routing.tsx'
import { RulesForm } from '../components/RulesForm.tsx'
import { EmptyState, ErrorState } from '../components/States.tsx'
import { useToast } from '../components/toast.ts'
import { Button, Card, Chip, FormError, LinkButton, Skeleton, Toggle } from '../components/ui.tsx'
import { errorMessage } from '../lib/errors.ts'
import { formatDate, formatMoney, timeAgo } from '../lib/format.ts'
import { draftFromRules, rulesFromDraft } from '../lib/rules.ts'
import { useNow } from '../lib/useNow.ts'
import { isBelowTarget, isOnSale } from '../lib/watchStatus.ts'

const PriceChart = lazy(() => import('../components/PriceChart.tsx'))

const RANGES: { value: PriceRange; label: string }[] = [
  { value: '30d', label: '30 days' },
  { value: '90d', label: '90 days' },
  { value: '1y', label: '1 year' },
  { value: 'all', label: 'All' },
]

/** The chart's content as text, for screen readers and anyone who prefers numbers. */
function PriceTable({ history, currency }: { history: PriceHistory; currency: string }) {
  return (
    <details className="mt-3 text-sm">
      <summary className="cursor-pointer rounded text-muted hover:text-fg">Show the prices as a table</summary>
      <table className="mt-2 w-full text-left">
        <thead className="text-muted">
          <tr>
            <th className="py-1 font-medium">Date</th>
            <th className="py-1 text-right font-medium">Price</th>
            <th className="py-1 text-right font-medium">Before discount</th>
          </tr>
        </thead>
        <tbody className="num">
          {history.points.map((point) => (
            <tr key={point.recordedAt} className="border-t border-line">
              <td className="py-1">{formatDate(point.recordedAt)}</td>
              <td className="py-1 text-right">{point.price && point.price.currency === currency ? formatMoney(currency, point.price.finalMinor) : 'Not for sale'}</td>
              <td className="py-1 text-right">{point.price && point.price.currency === currency ? formatMoney(currency, point.price.initialMinor) : ''}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  )
}

function PriceHistoryCard({ watch, now }: { watch: Watch; now: number }) {
  const [range, setRange] = useState<PriceRange>('90d')
  const history = usePriceHistory(watch.game.id, range)
  const currency = watch.price?.currency ?? history.data?.lowest?.price?.currency ?? null

  return (
    <Card className="p-4 sm:p-5">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h2 className="font-semibold">Price history</h2>
        <div role="group" aria-label="Time range" className="inline-flex rounded-button bg-raised p-1">
          {RANGES.map((item) => (
            <button
              key={item.value}
              type="button"
              aria-pressed={range === item.value}
              onClick={() => setRange(item.value)}
              className={`rounded-md px-2.5 py-1 text-xs font-medium transition ${range === item.value ? 'bg-surface text-fg shadow-soft' : 'text-muted hover:text-fg'}`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </div>
      {history.isPending ? (
        <Skeleton className="h-64 w-full sm:h-72" />
      ) : history.isError ? (
        <ErrorState error={history.error} onRetry={() => history.refetch()} />
      ) : currency === null || history.data.points.length === 0 ? (
        <p className="py-10 text-center text-muted">No prices recorded yet. The first check fills this in.</p>
      ) : (
        <figure>
          <Suspense fallback={<Skeleton className="h-64 w-full sm:h-72" />}>
            <PriceChart history={history.data} currency={currency} until={now} />
          </Suspense>
          <figcaption className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-muted">
            <span className="flex items-center gap-1.5">
              <span aria-hidden="true" className="h-0.5 w-5 rounded bg-accent" /> Price
            </span>
            <span className="flex items-center gap-1.5">
              <span aria-hidden="true" className="w-5 border-t-2 border-dashed border-faint" /> Before discount
            </span>
            <span>Prices in the {history.data.countryCode} store.</span>
          </figcaption>
          <PriceTable history={history.data} currency={currency} />
        </figure>
      )}
    </Card>
  )
}

function RulesCard({ watch }: { watch: Watch }) {
  const [draft, setDraft] = useState(() => draftFromRules(watch.rules))
  const [problem, setProblem] = useState<string>()
  const client = useQueryClient()
  const toast = useToast()
  const currency = watch.price?.currency ?? watch.rules.targetCurrency

  const saved = (updated: Watch) => {
    client.setQueryData(keys.watchForGame(updated.game.id), updated)
    void client.invalidateQueries({ queryKey: keys.watches, refetchType: 'none' })
  }
  const save = useMutation({
    mutationFn: (rules: WatchRulesInput) => updateWatch(watch.id, { rules }),
    onSuccess: (updated) => {
      saved(updated)
      setDraft(draftFromRules(updated.rules))
      toast('Rules saved.')
    },
  })
  const pause = useMutation({
    mutationFn: (paused: boolean) => updateWatch(watch.id, { paused }),
    onSuccess: (updated) => {
      saved(updated)
      toast(updated.paused ? 'Alerts paused for this game.' : 'Alerts are back on for this game.', 'info')
    },
    onError: (error) => toast(errorMessage(error), 'error'),
  })

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    const result = rulesFromDraft(draft, currency)
    if ('error' in result) {
      setProblem(result.error)
      return
    }
    setProblem(undefined)
    save.mutate(result.rules)
  }

  return (
    <Card className="p-4 sm:p-5">
      <h2 className="mb-4 font-semibold">Alert rules</h2>
      <form onSubmit={submit} className="space-y-4">
        <RulesForm
          draft={draft}
          onChange={setDraft}
          currency={currency}
          currentPriceMinor={watch.price?.finalMinor ?? null}
          comingSoon={watch.game.comingSoon || watch.rules.onRelease}
          disabled={save.isPending}
        />
        <FormError message={problem ?? (save.error ? errorMessage(save.error) : undefined)} />
        <Button type="submit" busy={save.isPending} className="w-full">
          Save rules
        </Button>
      </form>
      <div className="mt-5 border-t border-line pt-4">
        <Toggle
          label="Pause alerts"
          description="Keep tracking the price, but send nothing until you turn this off."
          checked={watch.paused}
          disabled={pause.isPending}
          onChange={(paused) => pause.mutate(paused)}
        />
      </div>
    </Card>
  )
}

function RemoveButton({ watch }: { watch: Watch }) {
  const [open, setOpen] = useState(false)
  const client = useQueryClient()
  const navigate = useNavigate()
  const toast = useToast()
  const remove = useMutation({
    mutationFn: () => deleteWatch(watch.id),
    onSuccess: async () => {
      client.removeQueries({ queryKey: keys.watchForGame(watch.game.id) })
      await client.invalidateQueries({ queryKey: keys.watches })
      toast(`${watch.game.name} was removed from your watchlist.`, 'info')
      navigate('/watchlist')
    },
  })
  return (
    <>
      <Button variant="dangerGhost" size="sm" onClick={() => setOpen(true)}>
        Remove from watchlist
      </Button>
      <Dialog open={open} onClose={() => setOpen(false)} title={`Remove ${watch.game.name}?`} description="Its rules are deleted and you get no more alerts for it. Its price history stays.">
        <FormError message={remove.error ? errorMessage(remove.error) : undefined} />
        <div className="mt-4 flex justify-end gap-2">
          <Button variant="secondary" onClick={() => setOpen(false)}>
            Keep it
          </Button>
          <Button variant="danger" busy={remove.isPending} onClick={() => remove.mutate()}>
            Remove
          </Button>
        </div>
      </Dialog>
    </>
  )
}

function AlertHistory({ watch, now }: { watch: Watch; now: number }) {
  const alerts = useAlerts(0, watch.id, 10)
  return (
    <Card className="p-4 sm:p-5">
      <h2 className="mb-4 font-semibold">Alerts for this game</h2>
      {alerts.isPending ? (
        <Skeleton className="h-24 w-full" />
      ) : alerts.isError ? (
        <ErrorState error={alerts.error} onRetry={() => alerts.refetch()} />
      ) : alerts.data.items.length === 0 ? (
        <p className="text-sm text-muted">No alerts yet. When this game matches one of your rules, the alert shows up here.</p>
      ) : (
        <AlertList alerts={alerts.data.items} now={now} showGame={false} />
      )}
    </Card>
  )
}

function Lowest({ watch }: { watch: Watch }) {
  const history = usePriceHistory(watch.game.id, 'all')
  const lowest = history.data?.lowest
  if (!lowest?.price) return null
  return (
    <p className="text-sm text-muted">
      Lowest tracked: <span className="num font-medium text-fg">{formatMoney(lowest.price.currency, lowest.price.finalMinor)}</span> on {formatDate(lowest.recordedAt)}
    </p>
  )
}

function GameView({ watch }: { watch: Watch }) {
  const now = useNow(30_000)
  const { game } = watch
  return (
    <div className="animate-rise space-y-6">
      <div className="relative overflow-hidden rounded-card border border-line bg-raised sm:h-72">
        {game.headerImageUrl ? (
          <>
            {/* On wide screens the store art keeps its own shape on the right, so its logo is never
                cropped, and a blurred copy of it fills the rest of the banner. */}
            <img
              src={game.headerImageUrl}
              alt=""
              aria-hidden="true"
              className="absolute inset-0 hidden h-full w-full scale-110 object-cover opacity-30 blur-2xl sm:block dark:opacity-50"
              referrerPolicy="no-referrer"
            />
            <img
              src={game.headerImageUrl}
              alt=""
              className="h-48 w-full object-cover sm:absolute sm:inset-y-0 sm:right-0 sm:h-full sm:w-auto sm:[mask-image:linear-gradient(to_right,transparent,black_35%)]"
              referrerPolicy="no-referrer"
            />
          </>
        ) : (
          <div className="h-48 w-full bg-gradient-to-br from-accent-soft to-raised sm:h-full" />
        )}
        <div
          aria-hidden="true"
          className="absolute inset-0 bg-gradient-to-t from-bg via-bg/40 to-transparent sm:bg-gradient-to-r sm:from-bg sm:from-15% sm:via-bg/50 sm:via-45% sm:to-transparent sm:to-70%"
        />
        <div className="absolute inset-x-0 bottom-0 p-4 sm:p-6">
          <div className="mb-2 flex flex-wrap gap-1.5">
            {isOnSale(watch) && <Chip tone="deal">On sale</Chip>}
            {isBelowTarget(watch) && <Chip tone="success">Below target</Chip>}
            {game.comingSoon && <Chip tone="accent">Coming soon{game.releaseDateText ? `: ${game.releaseDateText}` : ''}</Chip>}
            {watch.paused && <Chip>Paused</Chip>}
          </div>
          <h1 className="text-2xl font-semibold tracking-tight text-balance sm:text-4xl">{game.name}</h1>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card className="flex flex-wrap items-end justify-between gap-4 p-4 sm:p-5">
            <div className="space-y-1.5">
              <p className="text-sm text-muted">Price now in the {watch.countryCode} store</p>
              <PriceTag price={watch.price} free={game.free} comingSoon={game.comingSoon} size="lg" />
              <Lowest watch={watch} />
              <p className="text-xs text-muted">
                {watch.lastCheckedAt ? (
                  <>
                    Checked <span className="num">{timeAgo(watch.lastCheckedAt, now)}</span>
                  </>
                ) : (
                  'Waiting for the first check'
                )}
              </p>
            </div>
            <a href={game.storeUrl} target="_blank" rel="noreferrer" className="inline-flex h-10 items-center rounded-button border border-line-strong px-4 text-sm font-medium hover:bg-raised">
              Open in store
              <span className="sr-only"> (opens Steam)</span>
            </a>
          </Card>
          <PriceHistoryCard watch={watch} now={now} />
          <AlertHistory watch={watch} now={now} />
        </div>
        <div className="space-y-4">
          <RulesCard key={watch.id} watch={watch} />
          <div className="text-right">
            <RemoveButton watch={watch} />
          </div>
        </div>
      </div>
    </div>
  )
}

export function GameDetailPage() {
  const { gameId } = useParams()
  const id = Number(gameId)
  const valid = Number.isInteger(id) && id > 0
  const watch = useWatchForGame(valid ? id : 0)

  if (!valid) return <NotFoundPage />
  if (watch.isPending) {
    return (
      <div aria-busy="true" className="space-y-6">
        <Skeleton className="h-56 w-full rounded-card sm:h-80" />
        <div className="grid gap-6 lg:grid-cols-3">
          <Skeleton className="h-72 rounded-card lg:col-span-2" />
          <Skeleton className="h-72 rounded-card" />
        </div>
      </div>
    )
  }
  if (watch.isError) return <ErrorState error={watch.error} onRetry={() => watch.refetch()} />
  if (watch.data === null) {
    return (
      <EmptyState title="This game isn't on your watchlist" action={<LinkButton to="/watchlist">Go to your watchlist</LinkButton>}>
        It may have been removed. Add it again from your watchlist to see its prices and alerts.
      </EmptyState>
    )
  }
  return <GameView watch={watch.data} />
}
