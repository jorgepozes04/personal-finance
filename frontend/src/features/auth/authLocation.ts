import type { Location } from 'react-router'

export type AuthLocationState = { from?: Location; accountCreated?: boolean }

// The return location comes only from router state, never from the URL.
export function readAuthState(location: Location): AuthLocationState {
  return (location.state as AuthLocationState | null) ?? {}
}
