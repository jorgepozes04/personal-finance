import { Navigate, Outlet, useLocation } from 'react-router'
import type { AuthLocationState } from './authLocation'
import { SessionUnresolved } from './SessionUnresolved'
import { useSession } from './useSession'

export function RequireAuth() {
  const { data: user, isError, refetch } = useSession()
  const location = useLocation()

  if (user === undefined) return <SessionUnresolved failed={isError} onRetry={() => void refetch()} />
  if (user === null) {
    const state: AuthLocationState = { from: location }
    return <Navigate to="/entrar" replace state={state} />
  }
  return <Outlet />
}
