import { useQuery } from '@tanstack/react-query'
import { fetchMe } from '../../api/auth'
import { forgetUserData, SESSION_KEY } from '../../queryClient'

export function useSession() {
  return useQuery({
    queryKey: SESSION_KEY,
    queryFn: async ({ client }) => {
      const user = await fetchMe()
      // fetchMe turns 401 into null, so an expired session does not reach the cache's onError.
      if (!user && client.getQueryData(SESSION_KEY)) forgetUserData(client)
      return user
    },
    retry: false,
  })
}
