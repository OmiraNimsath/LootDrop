import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, ScrollRestoration, useLocation, useNavigate } from 'react-router'
import { useMe, useSignOut } from '../lib/session.ts'
import { useTheme } from '../lib/theme.ts'
import { RadarMark } from './Radar.tsx'
import { useToast } from './toast.ts'
import { buttonClass } from './buttonClass.ts'
import { LinkButton } from './ui.tsx'

const SIGNED_IN_NAV = [
  { to: '/watchlist', label: 'Watchlist' },
  { to: '/free-games', label: 'Free games' },
  { to: '/alerts', label: 'Alerts' },
  { to: '/settings', label: 'Settings' },
]

const SIGNED_OUT_NAV = [{ to: '/free-games', label: 'Free games' }]

function useScrolled(): boolean {
  const [scrolled, setScrolled] = useState(false)
  useEffect(() => {
    const update = () => setScrolled(window.scrollY > 4)
    update()
    window.addEventListener('scroll', update, { passive: true })
    return () => window.removeEventListener('scroll', update)
  }, [])
  return scrolled
}

function ThemeToggle() {
  const [theme, toggle] = useTheme()
  const next = theme === 'dark' ? 'light' : 'dark'
  return (
    <button type="button" onClick={toggle} className={buttonClass('ghost', 'icon')} aria-label={`Switch to ${next} theme`} title={`Switch to ${next} theme`}>
      {theme === 'dark' ? (
        <svg viewBox="0 0 20 20" className="size-5" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round">
          <circle cx="10" cy="10" r="3.5" />
          <path d="M10 2v2M10 16v2M2 10h2M16 10h2M4.3 4.3l1.4 1.4M14.3 14.3l1.4 1.4M4.3 15.7l1.4-1.4M14.3 5.7l1.4-1.4" />
        </svg>
      ) : (
        <svg viewBox="0 0 20 20" className="size-5" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round">
          <path d="M16.5 12.5A7 7 0 0 1 7.5 3.5a7 7 0 1 0 9 9Z" />
        </svg>
      )}
    </button>
  )
}

/** The account button and its menu: Settings and Sign out. Closes on Escape or a click elsewhere. */
function AccountMenu({ name, email }: { name: string; email: string }) {
  const [open, setOpen] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  const signOut = useSignOut()
  const navigate = useNavigate()
  const toast = useToast()

  useEffect(() => {
    if (!open) return
    const onClick = (event: MouseEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false)
    }
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false)
        button.current?.focus()
      }
    }
    document.addEventListener('mousedown', onClick)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onClick)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  const initials = name.trim().slice(0, 1).toUpperCase() || '?'

  return (
    <div className="relative" ref={root}>
      <button
        ref={button}
        type="button"
        aria-haspopup="true"
        aria-expanded={open}
        aria-label={`Account: ${name}`}
        onClick={() => setOpen((value) => !value)}
        className="grid size-8 place-items-center rounded-full bg-accent-soft text-sm font-semibold text-accent ring-1 ring-line-strong hover:ring-accent"
      >
        {initials}
      </button>
      {open && (
        <div className="absolute right-0 z-40 mt-2 w-60 animate-rise rounded-card border border-line bg-surface p-1.5 shadow-soft">
          <div className="border-b border-line px-3 py-2">
            <p className="truncate text-sm font-medium">{name}</p>
            <p className="truncate text-xs text-muted">{email}</p>
          </div>
          <Link to="/settings" onClick={() => setOpen(false)} className="mt-1 block rounded-md px-3 py-2 text-sm hover:bg-raised">
            Settings
          </Link>
          <button
            type="button"
            className="block w-full rounded-md px-3 py-2 text-left text-sm hover:bg-raised"
            onClick={() =>
              signOut.mutate(undefined, {
                onSuccess: () => toast('Signed out.', 'info'),
                onError: () => toast('Signing out failed. Try again.', 'error'),
                onSettled: () => navigate('/'),
              })
            }
          >
            Sign out
          </button>
        </div>
      )}
    </div>
  )
}

function NavLinks({ items, className, compact = false }: { items: { to: string; label: string }[]; className: string; compact?: boolean }) {
  return (
    <ul className={className}>
      {items.map((item) => (
        <li key={item.to}>
          <NavLink
            to={item.to}
            className={({ isActive }) =>
              `relative inline-flex h-9 items-center rounded-md px-3 text-sm font-medium whitespace-nowrap transition ${
                isActive
                  ? `text-fg after:absolute after:inset-x-3 after:h-0.5 after:rounded-full after:bg-accent ${compact ? 'after:bottom-0' : 'after:-bottom-[9px]'}`
                  : 'text-muted hover:text-fg'
              }`
            }
          >
            {item.label}
          </NavLink>
        </li>
      ))}
    </ul>
  )
}

function Header() {
  const scrolled = useScrolled()
  const me = useMe()
  const location = useLocation()
  const profile = me.data
  const items = profile ? SIGNED_IN_NAV : SIGNED_OUT_NAV
  const onAuthPage = location.pathname === '/signin' || location.pathname === '/register'

  return (
    <header
      className={`sticky top-0 z-30 border-b transition-colors ${
        scrolled ? 'border-line bg-bg/85 backdrop-blur-md' : 'border-transparent bg-transparent'
      }`}
    >
      <div className="mx-auto flex h-14 max-w-7xl items-center gap-2 px-4 sm:px-6">
        <Link to={profile ? '/watchlist' : '/'} className="mr-2 flex items-center gap-2 rounded-md font-semibold tracking-tight">
          <RadarMark />
          <span>LootDrop</span>
        </Link>
        <nav aria-label="Main" className="hidden md:block">
          <NavLinks items={items} className="flex items-center gap-1" />
        </nav>
        <div className="ml-auto flex items-center gap-2">
          <ThemeToggle />
          {profile ? (
            <AccountMenu name={profile.displayName} email={profile.email} />
          ) : (
            me.isSuccess &&
            !onAuthPage && (
              <>
                <LinkButton to="/signin" variant="ghost" size="sm">
                  Sign in
                </LinkButton>
                <div className="hidden sm:block">
                  <LinkButton to="/register" size="sm">
                    Create account
                  </LinkButton>
                </div>
              </>
            )
          )}
        </div>
      </div>
      {/* On small screens the links get their own row, scrolling sideways if needed. */}
      <nav aria-label="Main" className="overflow-x-auto border-t border-line px-2 md:hidden">
        <NavLinks items={items} className="flex items-center gap-1 py-1" compact />
      </nav>
    </header>
  )
}

function Footer() {
  return (
    <footer className="mt-16 border-t border-line">
      <div className="mx-auto flex max-w-7xl flex-col gap-2 px-4 py-8 text-sm text-muted sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <p>Not affiliated with Valve or Epic Games. Prices come from the public store pages.</p>
        <a href="https://github.com/lootdrop-org/LootDrop" className="rounded hover:text-fg" rel="noreferrer" target="_blank">
          Source on GitHub
        </a>
      </div>
    </footer>
  )
}

export function Layout() {
  return (
    <div className="flex min-h-dvh flex-col">
      <a href="#main" className="sr-only z-50 rounded-button bg-accent px-4 py-2 text-accent-ink focus:not-sr-only focus:fixed focus:top-2 focus:left-2">
        Skip to content
      </a>
      <Header />
      <main id="main" tabIndex={-1} className="mx-auto w-full max-w-7xl flex-1 px-4 pt-6 sm:px-6 sm:pt-10">
        <Outlet />
      </main>
      <Footer />
      <ScrollRestoration />
    </div>
  )
}
