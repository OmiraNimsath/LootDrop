// Every call to the backend goes through here. It does three things the pages shouldn't repeat:
//
// 1. CSRF: the session cookie is sent automatically, so another site could make the browser send
//    a forged request. The backend therefore wants every POST, PATCH and DELETE to carry the token
//    from the XSRF-TOKEN cookie in an X-XSRF-TOKEN header. Only JavaScript on this site can read
//    that cookie, so only this site can send the header.
// 2. Errors: the backend answers errors with RFC 9457 "problem details" JSON. They become an
//    ApiError with the HTTP status, the stable `code` (for logic) and the `detail` (for people).
// 3. Network failures become an ApiError too, with a message a person can act on.

const BASE = '/api'
const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'

export type FieldError = { field: string; message: string }

export class ApiError extends Error {
  readonly status: number
  /** The backend's stable error code, such as "EMAIL_TAKEN"; "NETWORK" if it couldn't be reached. */
  readonly code: string | undefined
  /** For VALIDATION_FAILED: which fields failed and why. */
  readonly fieldErrors: FieldError[]
  /** From a Retry-After header, for 429 and 503 answers. */
  readonly retryAfterSeconds: number | undefined

  constructor(status: number, code: string | undefined, message: string, fieldErrors: FieldError[] = [], retryAfterSeconds?: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
    this.retryAfterSeconds = retryAfterSeconds
  }
}

type Options = {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE'
  /** Sent as a JSON body. */
  json?: unknown
  /** Sent as an HTML form body (application/x-www-form-urlencoded), as sign-in expects. */
  form?: Record<string, string>
  signal?: AbortSignal
}

function readCookie(name: string): string | undefined {
  const prefix = `${name}=`
  const cookie = document.cookie.split('; ').find((part) => part.startsWith(prefix))
  return cookie === undefined ? undefined : decodeURIComponent(cookie.slice(prefix.length))
}

/**
 * Gets a CSRF cookie. The backend sets one on any response when the browser has none, but signing
 * in or out deletes it, so the first request afterwards may need to fetch one first.
 */
async function fetchCsrfCookie(): Promise<void> {
  try {
    await fetch(`${BASE}/me`, { credentials: 'same-origin', headers: { Accept: 'application/json' } })
  } catch {
    // The real request will report the network problem.
  }
}

async function readProblem(response: Response): Promise<{ code?: string; detail?: string; errors?: FieldError[] }> {
  if (!response.headers.get('Content-Type')?.includes('json')) {
    return {}
  }
  try {
    return (await response.json()) as { code?: string; detail?: string; errors?: FieldError[] }
  } catch {
    return {}
  }
}

function fallbackMessage(status: number): string {
  if (status === 401) return 'Sign in to continue.'
  if (status === 404) return 'That could not be found.'
  if (status === 429) return 'Too many requests. Wait a moment and try again.'
  if (status >= 500) return 'Something went wrong on our side. Try again in a moment.'
  return 'The request could not be completed.'
}

export async function request<T>(path: string, options: Options = {}, isRetry = false): Promise<T> {
  const method = options.method ?? 'GET'
  const headers: Record<string, string> = { Accept: 'application/json' }
  let body: BodyInit | undefined
  if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.json)
  } else if (options.form !== undefined) {
    body = new URLSearchParams(options.form)
  }
  if (method !== 'GET') {
    if (readCookie(CSRF_COOKIE) === undefined) {
      await fetchCsrfCookie()
    }
    const token = readCookie(CSRF_COOKIE)
    if (token !== undefined) {
      headers[CSRF_HEADER] = token
    }
  }

  let response: Response
  try {
    response = await fetch(`${BASE}${path}`, { method, headers, body, credentials: 'same-origin', signal: options.signal })
  } catch (error) {
    if (options.signal?.aborted) {
      throw error
    }
    throw new ApiError(0, 'NETWORK', 'LootDrop could not be reached. Check your connection and try again.')
  }

  if (!response.ok) {
    const problem = await readProblem(response)
    // The token was replaced (for example by signing in in another tab): get the new one, try once more.
    if (response.status === 403 && problem.code === 'CSRF_TOKEN_INVALID' && !isRetry) {
      await fetchCsrfCookie()
      return request<T>(path, options, true)
    }
    const retryAfter = Number(response.headers.get('Retry-After'))
    throw new ApiError(
      response.status,
      problem.code,
      problem.detail ?? fallbackMessage(response.status),
      problem.errors ?? [],
      Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : undefined,
    )
  }
  if (response.status === 204 || response.headers.get('Content-Length') === '0') {
    return undefined as T
  }
  return (await response.json()) as T
}

/** Builds a query string, leaving out empty values. */
export function query(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value))
    }
  }
  const text = search.toString()
  return text === '' ? '' : `?${text}`
}
