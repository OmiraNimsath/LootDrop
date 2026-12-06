import { Navigate, Outlet, isRouteErrorResponse, useLocation, useRouteError } from 'react-router'
import { useMe } from '../lib/session.ts'
import { ErrorState, EmptyState } from './States.tsx'
import { LinkButton, Skeleton } from './ui.tsx'

/** Pages for signed-in users only. Anyone else goes to sign in, and comes back here afterwards. */
export function RequireAuth() {
  const me = useMe()
  const location = useLocation()
  if (me.isPending) {
    return (
      <div aria-busy="true" className="space-y-4">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="h-64 w-full rounded-card" />
      </div>
    )
  }
  if (me.isError) {
    return <ErrorState error={me.error} onRetry={() => me.refetch()} />
  }
  if (me.data === null) {
    const next = encodeURIComponent(`${location.pathname}${location.search}`)
    return <Navigate to={`/signin?next=${next}`} replace />
  }
  return <Outlet />
}

/** The landing page is for visitors; signed-in users start at their watchlist. */
export function VisitorsOnly() {
  const me = useMe()
  if (me.data) return <Navigate to="/watchlist" replace />
  return <Outlet />
}

export function NotFoundPage() {
  return (
    <EmptyState title="Nothing on the radar here" action={<LinkButton to="/">Go to the home page</LinkButton>}>
      This page doesn't exist. The link may be old or mistyped.
    </EmptyState>
  )
}

/** Shown if a page crashes or fails to load, instead of a blank screen. */
export function RouteError() {
  const error = useRouteError()
  if (isRouteErrorResponse(error) && error.status === 404) {
    return (
      <div className="mx-auto max-w-3xl p-6">
        <NotFoundPage />
      </div>
    )
  }
  return (
    <div className="mx-auto max-w-3xl p-6">
      <ErrorState
        title="Something broke"
        error={error}
        onRetry={() => {
          window.location.reload()
        }}
      />
    </div>
  )
}
