import { useState } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import type { AuthLocationState } from './authLocation'
import { SessionUnresolved } from './SessionUnresolved'
import { useSession } from './useSession'

export type RequireAuthContext = { setLoggingOut: (loggingOut: boolean) => void }

export function RequireAuth() {
  const { data: user, isError, refetch } = useSession()
  const location = useLocation()
  const [loggingOut, setLoggingOut] = useState(false)

  if (user === undefined) return <SessionUnresolved failed={isError} onRetry={() => void refetch()} />
  if (user === null) {
    // After an explicit logout, the next person must not land on this person's page.
    const state: AuthLocationState = loggingOut ? {} : { from: location }
    return <Navigate to="/entrar" replace state={state} />
  }
  // The key remounts the screens when the user changes, so none keeps showing the old data.
  return <Outlet key={user.id} context={{ setLoggingOut } satisfies RequireAuthContext} />
}
