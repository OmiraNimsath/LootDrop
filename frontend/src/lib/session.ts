import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchMe, register, signIn, signOut } from '../api/endpoints.ts'

export const ME_KEY = ['me'] as const

/** The signed-in user: undefined while loading, null when signed out. */
export function useMe() {
  return useQuery({
    queryKey: ME_KEY,
    queryFn: ({ signal }) => fetchMe(signal),
    staleTime: 5 * 60_000,
  })
}

export function useSignIn() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ email, password }: { email: string; password: string }) => signIn(email, password),
    // Forget everything cached for whoever was here before, then load the new profile.
    onSuccess: async () => {
      client.removeQueries({ predicate: (query) => query.queryKey[0] !== ME_KEY[0] })
      await client.fetchQuery({ queryKey: ME_KEY, queryFn: ({ signal }) => fetchMe(signal) })
    },
  })
}

export function useRegister() {
  const client = useQueryClient()
  return useMutation({
    // Registering doesn't sign in by itself, so sign in straight after with the same details.
    mutationFn: async ({ email, password, displayName }: { email: string; password: string; displayName: string }) => {
      await register(email, password, displayName)
      await signIn(email, password)
    },
    onSuccess: async () => {
      await client.fetchQuery({ queryKey: ME_KEY, queryFn: ({ signal }) => fetchMe(signal) })
    },
  })
}

export function useSignOut() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: signOut,
    onSettled: () => {
      client.clear()
      client.setQueryData(ME_KEY, null)
    },
  })
}

/**
 * Where to go after signing in: the page that asked for it, but only a path on this site, so a
 * crafted link can't send someone elsewhere ("//evil.example" is another site).
 */
export function safeNext(next: string | null, fallback = '/watchlist'): string {
  return next !== null && next.startsWith('/') && !next.startsWith('//') && !next.startsWith('/\\') ? next : fallback
}
