import { describe, expect, it } from 'vitest'
import { fakeApi } from '../test/render.tsx'
import { ApiError, query, request } from './client.ts'

describe('request', () => {
  it('copies the CSRF cookie into the X-XSRF-TOKEN header on changes, not on reads', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/'
    const calls = fakeApi({ 'GET /me': { body: {} }, 'POST /watches': { status: 201, body: { id: 1 } } })

    await request('/me')
    await request('/watches', { method: 'POST', json: { rules: {} } })

    expect(calls[0].headers['X-XSRF-TOKEN']).toBeUndefined()
    expect(calls[1].headers['X-XSRF-TOKEN']).toBe('token-123')
    expect(calls[1].headers['Content-Type']).toBe('application/json')
  })

  it('fetches a CSRF cookie first when there is none, as after signing in', async () => {
    const calls = fakeApi({
      'GET /me': () => {
        document.cookie = 'XSRF-TOKEN=fresh; path=/'
        return { status: 401, body: { code: 'UNAUTHENTICATED' } }
      },
      'POST /auth/logout': { status: 204 },
    })

    await request('/auth/logout', { method: 'POST' })

    expect(calls.map((call) => `${call.method} ${call.path}`)).toEqual(['GET /me', 'POST /auth/logout'])
    expect(calls[1].headers['X-XSRF-TOKEN']).toBe('fresh')
  })

  it('tries once more with a new token when the old one was rejected', async () => {
    document.cookie = 'XSRF-TOKEN=old; path=/'
    let attempts = 0
    const calls = fakeApi({
      'GET /me': () => {
        document.cookie = 'XSRF-TOKEN=new; path=/'
        return { body: {} }
      },
      'PATCH /me': (call) => {
        attempts++
        return call.headers['X-XSRF-TOKEN'] === 'new' ? { body: { ok: true } } : { status: 403, body: { code: 'CSRF_TOKEN_INVALID', detail: 'Reload the page.' } }
      },
    })

    await expect(request('/me', { method: 'PATCH', json: {} })).resolves.toEqual({ ok: true })
    expect(attempts).toBe(2)
    expect(calls).toHaveLength(3)
  })

  it('turns problem details into an ApiError with the code, field errors and Retry-After', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    fakeApi({
      'POST /auth/register': {
        status: 400,
        body: { code: 'VALIDATION_FAILED', detail: 'Check these fields.', errors: [{ field: 'password', message: 'size must be between 10 and 72' }] },
      },
      'POST /me/test-notification': { status: 429, body: { code: 'TOO_MANY_TEST_ALERTS', detail: 'Wait a minute.' }, headers: { 'Retry-After': '42' } },
    })

    const invalid = await request('/auth/register', { method: 'POST', json: {} }).catch((error: unknown) => error)
    expect(invalid).toBeInstanceOf(ApiError)
    expect(invalid).toMatchObject({ status: 400, code: 'VALIDATION_FAILED', message: 'Check these fields.', fieldErrors: [{ field: 'password', message: 'size must be between 10 and 72' }] })

    const limited = await request('/me/test-notification', { method: 'POST' }).catch((error: unknown) => error)
    expect(limited).toMatchObject({ status: 429, code: 'TOO_MANY_TEST_ALERTS', retryAfterSeconds: 42 })
  })

  it('reports an unreachable server in words a person can act on', async () => {
    fakeApi({})
    globalThis.fetch = async () => {
      throw new TypeError('Failed to fetch')
    }

    await expect(request('/me')).rejects.toMatchObject({ code: 'NETWORK', message: expect.stringContaining('could not be reached') })
  })

  it('returns nothing for 204 No Content', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    fakeApi({ 'DELETE /watches/3': { status: 204 } })

    await expect(request('/watches/3', { method: 'DELETE' })).resolves.toBeUndefined()
  })
})

describe('query', () => {
  it('leaves out empty values', () => {
    expect(query({ page: 0, size: 20, watchId: undefined, sort: '' })).toBe('?page=0&size=20')
    expect(query({})).toBe('')
  })
})
