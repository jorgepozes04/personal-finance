import { useQuery } from '@tanstack/react-query'
import { fetchMe, type User } from '../../api/auth'
import { forgetUserData, SESSION_KEY } from '../../queryClient'

export function useSession() {
  return useQuery({
    queryKey: SESSION_KEY,
    queryFn: async ({ client }) => {
      const user = await fetchMe()
      // The session can expire, or change hands in another tab, without any request failing here.
      const previous = client.getQueryData<User | null>(SESSION_KEY)
      if (previous && previous.id !== user?.id) forgetUserData(client)
      return user
    },
    retry: false,
  })
}
