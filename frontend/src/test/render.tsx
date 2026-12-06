import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { vi } from 'vitest'
import { Toaster } from '../components/Toaster.tsx'
import { createQueryClient } from '../lib/queryClient.ts'
import { routes } from '../routes.tsx'

export type Call = { method: string; path: string; body: unknown; headers: Record<string, string> }
type Reply = { status?: number; body?: unknown; headers?: Record<string, string> }
type Handler = Reply | ((call: Call) => Reply)

/**
 * Replaces fetch with a fake backend. Keys are "METHOD /path" (the path after /api, with its
 * query string); anything not listed answers 404, so a missing stub shows up as a failing test.
 */
export function fakeApi(handlers: Record<string, Handler>): Call[] {
  const calls: Call[] = []
  vi.stubGlobal('fetch', async (input: string, init: RequestInit = {}) => {
    const url = new URL(input, 'http://localhost')
    const path = url.pathname.replace(/^\/api/, '') + url.search
    const method = init.method ?? 'GET'
    const headers = (init.headers ?? {}) as Record<string, string>
    let body: unknown = init.body
    if (typeof init.body === 'string') body = JSON.parse(init.body)
    else if (init.body instanceof URLSearchParams) body = Object.fromEntries(init.body)
    const call = { method, path, body, headers }
    calls.push(call)
    const handler = handlers[`${method} ${path}`]
    const reply = typeof handler === 'function' ? handler(call) : (handler ?? { status: 404, body: { code: 'NOT_STUBBED', detail: `${method} ${path}` } })
    const status = reply.status ?? 200
    const isJson = reply.body !== undefined
    return new Response(status === 204 || !isJson ? null : JSON.stringify(reply.body), {
      status,
      headers: { ...(isJson ? { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' } : {}), ...reply.headers },
    })
  })
  return calls
}

export const PROFILE = {
  email: 'ann@example.com',
  displayName: 'Ann',
  countryCode: 'LK',
  emailAlerts: true,
  epicAlerts: false,
  discordWebhookConfigured: false,
  createdAt: '2026-12-01T10:00:00Z',
}

export const signedOut = { status: 401, body: { code: 'UNAUTHENTICATED', detail: 'Sign in to continue.' } }

/** Renders the whole app at `path`, with a fresh cache, as the browser would show it. */
export function renderApp(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  const client = createQueryClient()
  client.setDefaultOptions({ queries: { retry: false } })
  const view = render(
    <QueryClientProvider client={client}>
      <Toaster>
        <RouterProvider router={router} />
      </Toaster>
    </QueryClientProvider>,
  )
  return { ...view, router, client }
}
