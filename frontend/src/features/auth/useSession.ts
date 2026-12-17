import { useQuery } from '@tanstack/react-query'
import { fetchMe, type User } from '../../api/auth'
import { forgetUserData, SESSION_KEY } from '../../queryClient'

export function useSession() {
  return useQuery({
    queryKey: SESSION_KEY,
    queryFn: async ({ client, signal }) => {
      const user = await fetchMe()
      // The session can expire, or change hands in another tab, without any request failing here.
      const previous = client.getQueryData<User | null>(SESSION_KEY)
      // A superseded check must not clear data that mounted screens are still using.
      if (!signal.aborted && previous && previous.id !== user?.id) forgetUserData(client)
      return user
    },
    retry: false,
  })
}
