import { useEffect, useState } from 'react'
import { fetchHello } from './api/hello.ts'

type ApiStatus =
  | { state: 'loading' }
  | { state: 'ok'; message: string }
  | { state: 'error' }

export default function App() {
  const [status, setStatus] = useState<ApiStatus>({ state: 'loading' })

  useEffect(() => {
    // Abort the request if the component unmounts before it finishes
    // (React's StrictMode mounts components twice in development).
    const controller = new AbortController()

    fetchHello(controller.signal)
      .then((hello) => setStatus({ state: 'ok', message: hello.message }))
      .catch(() => {
        if (!controller.signal.aborted) {
          setStatus({ state: 'error' })
        }
      })

    return () => controller.abort()
  }, [])

  return (
    <main className="grid min-h-dvh place-items-center bg-zinc-50 px-6 text-zinc-900 dark:bg-zinc-950 dark:text-zinc-100">
      <div className="max-w-md text-center">
        <p className="text-sm font-medium text-violet-700 dark:text-violet-400">Coming soon</p>
        <h1 className="mt-2 text-5xl font-semibold tracking-tight">LootDrop</h1>
        <p className="mt-4 text-zinc-600 dark:text-zinc-400">
          Watches PC game prices and tells you when to buy.
        </p>
        <ApiStatusBadge status={status} />
      </div>
    </main>
  )
}

const badgeStyles: Record<ApiStatus['state'], string> = {
  loading: 'border-zinc-300 text-zinc-600 dark:border-zinc-700 dark:text-zinc-400',
  ok: 'border-emerald-600/40 text-emerald-700 dark:text-emerald-400',
  error: 'border-rose-600/40 text-rose-700 dark:text-rose-400',
}

function badgeText(status: ApiStatus): string {
  switch (status.state) {
    case 'loading':
      return 'Checking API…'
    case 'ok':
      return `API says: ${status.message}`
    case 'error':
      return 'API unreachable. Is the backend running?'
  }
}

function ApiStatusBadge({ status }: Readonly<{ status: ApiStatus }>) {
  // <output> is a live region: screen readers announce its text when it changes.
  // It stays mounted across states so the announcement is reliable.
  return (
    <output
      className={`mt-8 inline-flex items-center gap-2 rounded-full border px-4 py-1.5 text-sm ${badgeStyles[status.state]}`}
    >
      {badgeText(status)}
    </output>
  )
}
