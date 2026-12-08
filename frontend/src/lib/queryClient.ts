import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client.ts'
import { ME_KEY } from './session.ts'

/**
 * The cache behind every query. Two app-wide rules live here:
 * - a 401 anywhere means the session ended (expired, or signed out in another tab), so the app
 *   forgets the user and the protected pages send them to sign in;
 * - 4xx answers are not retried, because asking again gets the same answer. Network errors and
 *   5xx are retried twice.
 */
export function createQueryClient(): QueryClient {
  const client: QueryClient = new QueryClient({
    queryCache: new QueryCache({ onError: (error) => signedOutOn401(error) }),
    mutationCache: new MutationCache({ onError: (error) => signedOutOn401(error) }),
    defaultOptions: {
      queries: {
        retry: (failures, error) => !(error instanceof ApiError && error.status >= 400 && error.status < 500) && failures < 2,
      },
      mutations: { retry: false },
    },
  })

  function signedOutOn401(error: unknown) {
    if (error instanceof ApiError && error.status === 401 && client.getQueryData(ME_KEY)) {
      client.setQueryData(ME_KEY, null)
    }
  }

  return client
}
