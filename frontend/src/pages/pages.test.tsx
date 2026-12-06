import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import type { Alert, FreeGames, Watch } from '../api/types.ts'
import { fakeApi, PROFILE, renderApp, signedOut } from '../test/render.tsx'

const ELDEN: Watch = {
  id: 7,
  game: {
    id: 42,
    store: 'STEAM',
    storeGameId: '1245620',
    name: 'ELDEN RING',
    headerImageUrl: null,
    storeUrl: 'https://store.steampowered.com/app/1245620/',
    free: false,
    comingSoon: false,
    releaseDateText: null,
  },
  countryCode: 'LK',
  price: { currency: 'USD', initialMinor: 5999, finalMinor: 2999, discountPercent: 50 },
  lastCheckedAt: new Date(Date.now() - 12 * 60_000).toISOString(),
  rules: { anyDiscount: true, minDiscountPercent: null, targetPriceMinor: 3000, targetCurrency: 'USD', onRelease: false, freeToKeep: true },
  paused: false,
  createdAt: '2026-12-01T10:00:00Z',
}

const HADES: Watch = {
  ...ELDEN,
  id: 8,
  game: { ...ELDEN.game, id: 43, storeGameId: '1145360', name: 'Hades' },
  price: { currency: 'USD', initialMinor: 2499, finalMinor: 2499, discountPercent: 0 },
  rules: { ...ELDEN.rules, targetPriceMinor: null, targetCurrency: null },
}

const page = <T,>(items: T[]) => ({ items, page: 0, size: 100, totalItems: items.length, totalPages: 1 })

describe('signing in', () => {
  it('sends a signed-out visitor from a private page to sign in, and back again afterwards', async () => {
    let signedIn = false
    const calls = fakeApi({
      'GET /me': () => (signedIn ? { body: PROFILE } : signedOut),
      'POST /auth/login': (call) => {
        const form = call.body as Record<string, string>
        if (form.password !== 'correct horse battery') return { status: 401, body: { code: 'BAD_CREDENTIALS', detail: 'The email or password is incorrect.' } }
        signedIn = true
        return { status: 204 }
      },
      'GET /watches?sort=newest&size=100': { body: page([ELDEN]) },
    })
    const user = userEvent.setup()
    const { router } = renderApp('/watchlist')

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?next=%2Fwatchlist')

    await user.type(screen.getByLabelText('Email'), 'ann@example.com')
    await user.type(screen.getByLabelText('Password'), 'wrong password')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The email or password is incorrect.')

    await user.clear(screen.getByLabelText('Password'))
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('heading', { name: "Games you're watching" })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/watchlist')
    // Sign-in is an HTML form post, as Spring Security expects.
    expect(calls.findLast((call) => call.path === '/auth/login')?.body).toEqual({ email: 'ann@example.com', password: 'correct horse battery' })
  })

  it('checks the registration form before sending, and shows a taken email next to its field', async () => {
    fakeApi({
      'GET /me': signedOut,
      'POST /auth/register': { status: 409, body: { code: 'EMAIL_TAKEN', detail: 'An account with this email already exists. Try signing in.' } },
    })
    const user = userEvent.setup()
    renderApp('/register')

    await user.click(await screen.findByRole('button', { name: 'Create account' }))
    expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('Enter a name to show in LootDrop.')
    expect(screen.getByLabelText('Password')).toHaveAccessibleDescription('Use at least 10 characters.')

    await user.type(screen.getByLabelText('Name'), 'Ann')
    await user.type(screen.getByLabelText('Email'), 'ann@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('An account with this email already exists. Try signing in.'))
    expect(screen.getByLabelText('Email')).toBeInvalid()
  })
})

describe('watchlist', () => {
  it('shows each game with its price, discount, status and last check, and filters them', async () => {
    fakeApi({ 'GET /me': { body: PROFILE }, 'GET /watches?sort=newest&size=100': { body: page([HADES, ELDEN]) } })
    const user = userEvent.setup()
    renderApp('/watchlist')

    const cards = within(await screen.findByRole('list', { name: 'Your games' })).getAllByRole('listitem')
    // On sale first: ELDEN RING, though added before Hades.
    expect(within(cards[0]).getByRole('link', { name: 'ELDEN RING' })).toHaveAttribute('href', '/games/42')
    expect(within(cards[0]).getByText('−50%')).toBeInTheDocument()
    expect(within(cards[0]).getByText('$29.99')).toBeInTheDocument()
    expect(within(cards[0]).getByText('$59.99')).toBeInTheDocument()
    expect(within(cards[0]).getByText('On sale')).toBeInTheDocument()
    expect(within(cards[0]).getByText('Below target')).toBeInTheDocument()
    expect(within(cards[0]).getByText('12 min ago')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Below target' }))
    expect(within(screen.getByRole('list', { name: 'Your games' })).getAllByRole('listitem')).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Paused' }))
    expect(screen.getByText('No games match this filter right now.')).toBeInTheDocument()
  })

  it('invites an empty watchlist to add a first game', async () => {
    fakeApi({ 'GET /me': { body: PROFILE }, 'GET /watches?sort=newest&size=100': { body: page([]) } })
    renderApp('/watchlist')

    expect(await screen.findByRole('heading', { name: 'Your watchlist is empty' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add your first game' })).toBeInTheDocument()
  })

  it('adds a game from a pasted link with the chosen rules', async () => {
    let watches: Watch[] = []
    const calls = fakeApi({
      'GET /me': { body: PROFILE },
      'GET /watches?sort=newest&size=100': () => ({ body: page(watches) }),
      'POST /games/resolve': {
        body: { store: 'STEAM', storeGameId: '1245620', name: 'ELDEN RING', type: 'game', headerImageUrl: null, storeUrl: ELDEN.game.storeUrl, free: false, comingSoon: false, releaseDateText: null, price: ELDEN.price, country: 'LK' },
      },
      'POST /watches': () => {
        watches = [ELDEN]
        return { status: 201, body: ELDEN }
      },
    })
    const user = userEvent.setup()
    renderApp('/watchlist')

    await user.click(await screen.findByRole('button', { name: 'Add your first game' }))
    const dialog = await screen.findByRole('dialog', { name: 'Add a game' })
    await user.type(within(dialog).getByLabelText('Steam store link or app ID'), 'https://store.steampowered.com/app/1245620/')
    await user.click(within(dialog).getByRole('button', { name: 'Find' }))

    expect(await within(dialog).findByText('ELDEN RING')).toBeInTheDocument()
    await user.click(within(dialog).getByLabelText('At least'))
    await user.clear(within(dialog).getByLabelText('Minimum discount in percent'))
    await user.type(within(dialog).getByLabelText('Minimum discount in percent'), '40')
    await user.click(within(dialog).getByRole('button', { name: 'Add to watchlist' }))

    expect(await screen.findByText('ELDEN RING is on your watchlist.')).toBeInTheDocument()
    expect(calls.find((call) => call.method === 'POST' && call.path === '/watches')?.body).toEqual({
      game: { appId: 1245620 },
      rules: { anyDiscount: false, minDiscountPercent: 40, targetPriceMinor: null, onRelease: false, freeToKeep: true },
    })
    expect(await screen.findByRole('link', { name: 'ELDEN RING' })).toBeInTheDocument()
  })
})

describe('game page', () => {
  const alert: Alert = {
    id: 1,
    type: 'DISCOUNT_STARTED',
    title: 'ELDEN RING is 50% off',
    text: 'Now USD 29.99 (was USD 59.99) in the LK store.',
    details: [
      { label: 'Was', value: 'USD 59.99' },
      { label: 'Lowest tracked', value: 'USD 29.99 (now)' },
    ],
    gameId: 42,
    gameName: 'ELDEN RING',
    imageUrl: null,
    storeUrl: ELDEN.game.storeUrl,
    link: 'http://localhost:5173/games/42',
    createdAt: new Date().toISOString(),
    deliveries: [
      { channel: 'EMAIL', status: 'SENT', attempts: 1, sentAt: new Date().toISOString(), problem: null },
      { channel: 'DISCORD', status: 'FAILED', attempts: 1, sentAt: null, problem: 'The Discord post could not be delivered. Check your webhook in settings.' },
    ],
  }

  it('shows the price, lowest price, this game’s alerts, and saves changed rules', async () => {
    const calls = fakeApi({
      'GET /me': { body: PROFILE },
      'GET /watches?gameId=42&size=1': { body: page([ELDEN]) },
      'GET /games/42/prices?range=90d': { body: { gameId: 42, countryCode: 'LK', range: '90d', points: [], lowest: null, lastCheckedAt: null } },
      'GET /games/42/prices?range=all': {
        body: { gameId: 42, countryCode: 'LK', range: 'all', points: [], lowest: { recordedAt: '2026-11-20T10:00:00Z', price: { ...ELDEN.price, finalMinor: 1999 } }, lastCheckedAt: null },
      },
      'GET /alerts?page=0&size=10&watchId=7': { body: { items: [alert], page: 0, size: 10, totalItems: 1, totalPages: 1 } },
      'PATCH /watches/7': (call) => ({ body: { ...ELDEN, rules: { ...ELDEN.rules, ...(call.body as { rules: object }).rules } } }),
    })
    const user = userEvent.setup()
    renderApp('/games/42')

    expect(await screen.findByRole('heading', { level: 1, name: 'ELDEN RING' })).toBeInTheDocument()
    expect(await screen.findByText('$19.99')).toBeInTheDocument()
    expect(screen.getByText(/on 20 Nov 2026/)).toBeInTheDocument()
    expect(await screen.findByText('ELDEN RING is 50% off')).toBeInTheDocument()
    expect(screen.getByText('Email sent')).toBeInTheDocument()
    expect(screen.getByText('Discord failed')).toBeInTheDocument()
    expect(screen.getByText('The Discord post could not be delivered. Check your webhook in settings.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Open in store/ })).toHaveAttribute('href', ELDEN.game.storeUrl)

    const target = screen.getByLabelText('Target price in USD')
    expect(target).toHaveValue('30.00')
    await user.clear(target)
    await user.type(target, '25')
    await user.click(screen.getByRole('button', { name: 'Save rules' }))

    expect(await screen.findByText('Rules saved.')).toBeInTheDocument()
    expect(calls.find((call) => call.method === 'PATCH')?.body).toEqual({
      rules: { anyDiscount: true, minDiscountPercent: null, targetPriceMinor: 2500, onRelease: false, freeToKeep: true },
    })
  })

  it('says so when the game is not on the watchlist', async () => {
    fakeApi({ 'GET /me': { body: PROFILE }, 'GET /watches?gameId=99&size=1': { body: page([]) } })
    renderApp('/games/99')

    expect(await screen.findByRole('heading', { name: "This game isn't on your watchlist" })).toBeInTheDocument()
  })
})

describe('free games', () => {
  it('lists free-now games with a countdown to the end, and upcoming ones to the start', async () => {
    const day = 86_400_000
    const games: FreeGames = {
      freeNow: [{ title: 'Strange Antiquities', imageUrl: null, storeUrl: 'https://store.epicgames.com/en-US/p/strange-antiquities-e37660', normalPrice: { currency: 'USD', amountMinor: 839 }, startsAt: new Date(Date.now() - day).toISOString(), endsAt: new Date(Date.now() + 2 * day + 3_600_000).toISOString(), teaser: false }],
      comingNext: [{ title: 'Mystery Game', imageUrl: null, storeUrl: 'https://store.epicgames.com/en-US/free-games', normalPrice: null, startsAt: new Date(Date.now() + 3 * day).toISOString(), endsAt: new Date(Date.now() + 10 * day).toISOString(), teaser: true }],
      checkedAt: new Date().toISOString(),
    }
    fakeApi({ 'GET /me': signedOut, 'GET /epic/free-games': { body: games } })
    renderApp('/free-games')

    const freeNow = await screen.findByRole('region', { name: 'Free now' })
    expect(within(freeNow).getByText('Strange Antiquities')).toBeInTheDocument()
    expect(within(freeNow).getByText('$8.39')).toBeInTheDocument()
    expect(within(freeNow).getByText(/^2d 0[01]h/)).toBeInTheDocument()
    expect(within(freeNow).getByRole('link', { name: /Claim on Epic/ })).toHaveAttribute('href', games.freeNow[0].storeUrl)

    const next = screen.getByRole('region', { name: 'Coming next' })
    expect(within(next).getByText('Mystery game')).toBeInTheDocument()
    // A teaser has no real store page yet, so it gets no link.
    expect(within(next).queryByRole('link')).not.toBeInTheDocument()
  })
})

describe('settings', () => {
  it('refuses a webhook that is not Discord’s, and reports the test alert per channel', async () => {
    const calls = fakeApi({
      'GET /me': { body: PROFILE },
      'POST /me/test-notification': { body: { results: [{ channel: 'EMAIL', sent: true, problem: null }] } },
    })
    const user = userEvent.setup()
    renderApp('/settings')

    await user.type(await screen.findByLabelText('Discord webhook URL'), 'https://evil.example/api/webhooks/1/x')
    await user.click(screen.getByRole('button', { name: 'Save webhook' }))
    expect(screen.getByLabelText('Discord webhook URL')).toHaveAccessibleDescription(/starts with https:\/\/discord\.com\/api\/webhooks\//)
    expect(calls.some((call) => call.method === 'PATCH')).toBe(false)

    await user.click(screen.getByRole('button', { name: 'Send test alert' }))
    expect(await screen.findByText('Email: sent. Check that it arrived.')).toBeInTheDocument()
  })
})

describe('theme', () => {
  it('switches theme, remembers it and updates the browser bar colour', async () => {
    document.head.innerHTML = '<meta name="theme-color" content="#f8f8fa">'
    fakeApi({ 'GET /me': signedOut, 'GET /epic/free-games': { body: { freeNow: [], comingNext: [], checkedAt: null } } })
    const user = userEvent.setup()
    renderApp('/free-games')

    await user.click(await screen.findByRole('button', { name: 'Switch to dark theme' }))

    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem('lootdrop-theme')).toBe('dark')
    expect(document.querySelector('meta[name="theme-color"]')).toHaveAttribute('content', '#0b0b10')
    expect(screen.getByRole('button', { name: 'Switch to light theme' })).toBeInTheDocument()
  })
})
