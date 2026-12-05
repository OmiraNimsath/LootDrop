import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App.tsx'

describe('App', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows the greeting from the API', async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json({ message: 'Hello from LootDrop' }))
    vi.stubGlobal('fetch', fetchMock)

    render(<App />)

    expect(screen.getByRole('heading', { name: 'LootDrop' })).toBeInTheDocument()
    // The badge is a live region (role "status") so screen readers hear the result.
    expect(await screen.findByText('API says: Hello from LootDrop')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('API says: Hello from LootDrop')
    expect(fetchMock).toHaveBeenCalledWith('/api/hello', expect.anything())
  })

  it('shows an error when the API cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    render(<App />)

    expect(await screen.findByText(/API unreachable/)).toBeInTheDocument()
  })

  it('shows an error when the API answers with a server error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 503 })))

    render(<App />)

    expect(await screen.findByText(/API unreachable/)).toBeInTheDocument()
  })
})
