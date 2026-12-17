import type { QueryClient } from '@tanstack/react-query'
import { login } from '../../api/auth'
import { SESSION_KEY } from '../../queryClient'

export async function startSession(
  queryClient: QueryClient,
  credentials: { email: string; password: string },
) {
  await login(credentials)
  await queryClient.invalidateQueries({ queryKey: SESSION_KEY }, { throwOnError: true })
}
