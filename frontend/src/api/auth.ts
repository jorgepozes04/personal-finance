import { ApiError, UncertainWriteError, apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type User = components['schemas']['UserResponse']
export type RegisterInput = components['schemas']['RegisterRequest']

export async function fetchMe(): Promise<User | null> {
  try {
    return await apiFetch<User>('/api/auth/me')
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

// Registering, logging in and logging out have no list to check, so they keep the plain network error.
async function withPlainNetworkError<T>(request: Promise<T>): Promise<T> {
  try {
    return await request
  } catch (error) {
    throw error instanceof UncertainWriteError ? error.cause : error
  }
}

export function register(input: RegisterInput): Promise<User> {
  return withPlainNetworkError(sendJson<User>('POST', '/api/auth/register', input))
}

export function login(input: { email: string; password: string }): Promise<void> {
  return withPlainNetworkError(
    apiFetch<void>('/api/auth/login', {
      method: 'POST',
      body: new URLSearchParams(input),
    }),
  )
}

export function logout(): Promise<void> {
  return withPlainNetworkError(apiFetch<void>('/api/auth/logout', { method: 'POST' }))
}
