import type { RouteObject } from 'react-router'
import { Layout } from './components/Layout.tsx'
import { NotFoundPage, RequireAuth, RouteError, VisitorsOnly } from './components/Routing.tsx'
import { AlertsPage } from './pages/Alerts.tsx'
import { RegisterPage, SignInPage } from './pages/Auth.tsx'
import { FreeGamesPage } from './pages/FreeGames.tsx'
import { GameDetailPage } from './pages/GameDetail.tsx'
import { LandingPage } from './pages/Landing.tsx'
import { SettingsPage } from './pages/Settings.tsx'
import { WatchlistPage } from './pages/Watchlist.tsx'

/**
 * Every page and its address. Alert emails link to /games/{id}, /watchlist and /settings, so
 * those paths must stay. In production CloudFront answers unknown paths with index.html, and
 * this router then shows the right page (or "not found").
 */
export const routes: RouteObject[] = [
  {
    element: <Layout />,
    errorElement: <RouteError />,
    children: [
      { element: <VisitorsOnly />, children: [{ index: true, element: <LandingPage /> }] },
      { path: 'signin', element: <SignInPage /> },
      { path: 'register', element: <RegisterPage /> },
      { path: 'free-games', element: <FreeGamesPage /> },
      {
        element: <RequireAuth />,
        children: [
          { path: 'watchlist', element: <WatchlistPage /> },
          { path: 'games/:gameId', element: <GameDetailPage /> },
          { path: 'alerts', element: <AlertsPage /> },
          { path: 'settings', element: <SettingsPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
