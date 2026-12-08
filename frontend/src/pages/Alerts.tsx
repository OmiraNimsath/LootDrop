import { useSearchParams } from 'react-router'
import { useAlerts } from '../api/queries.ts'
import { AlertList } from '../components/AlertList.tsx'
import { EmptyState, ErrorState } from '../components/States.tsx'
import { Button, LinkButton, PageHeader, Skeleton } from '../components/ui.tsx'
import { useNow } from '../lib/useNow.ts'

export function AlertsPage() {
  const [params, setParams] = useSearchParams()
  const page = Math.max(0, Number(params.get('page')) || 0)
  const alerts = useAlerts(page)
  const now = useNow(30_000)
  const go = (next: number) => {
    setParams(next === 0 ? {} : { page: String(next) })
    window.scrollTo({ top: 0 })
  }

  return (
    <div className="animate-rise">
      <PageHeader eyebrow="Alerts" title="What LootDrop told you" description="Every alert, newest first, and whether the email and Discord post arrived." />
      {alerts.isPending ? (
        <div aria-busy="true" className="space-y-3">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} className="h-28 w-full rounded-card" />
          ))}
        </div>
      ) : alerts.isError ? (
        <ErrorState error={alerts.error} onRetry={() => alerts.refetch()} />
      ) : alerts.data.items.length === 0 && page === 0 ? (
        <EmptyState title="No alerts yet" action={<LinkButton to="/watchlist">Go to your watchlist</LinkButton>}>
          When a game on your watchlist matches one of your rules, or Epic gives a game away, the alert shows up here too.
        </EmptyState>
      ) : (
        <>
          <AlertList alerts={alerts.data.items} now={now} />
          {alerts.data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-6 flex items-center justify-between gap-4">
              <Button variant="secondary" disabled={page === 0} onClick={() => go(page - 1)}>
                Newer
              </Button>
              <p className="num text-sm text-muted">
                Page {page + 1} of {alerts.data.totalPages}
              </p>
              <Button variant="secondary" disabled={page + 1 >= alerts.data.totalPages} onClick={() => go(page + 1)}>
                Older
              </Button>
            </nav>
          )}
        </>
      )}
    </div>
  )
}
