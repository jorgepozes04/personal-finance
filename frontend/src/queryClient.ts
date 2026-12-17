import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { ApiError } from './api/client'

const MAX_RETRIES = 3

export const SESSION_KEY = ['session']

export function isUnauthorized(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401
}

export function forgetUserData(queryClient: QueryClient) {
  queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== SESSION_KEY[0] })
}

// Not clear(): it would detach the mounted useSession, which could miss the null.
// Cancelling first keeps a response already on its way from restoring the previous user.
export async function endSession(queryClient: QueryClient) {
  await queryClient.cancelQueries()
  queryClient.setQueryData(SESSION_KEY, null)
  forgetUserData(queryClient)
}

export function createQueryClient(): QueryClient {
  // A 401 without a session is a wrong password, not an expired session.
  function endExpiredSession(error: unknown) {
    if (isUnauthorized(error) && queryClient.getQueryData(SESSION_KEY)) void endSession(queryClient)
  }

  const queryClient = new QueryClient({
    queryCache: new QueryCache({ onError: endExpiredSession }),
    mutationCache: new MutationCache({ onError: endExpiredSession }),
    // The API may be on this machine, so requests must not wait for internet access.
    defaultOptions: {
      queries: {
        networkMode: 'always',
        retry: (failures, error) => !isUnauthorized(error) && failures < MAX_RETRIES,
      },
      mutations: { networkMode: 'always' },
    },
  })
  return queryClient
}
