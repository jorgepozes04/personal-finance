import { ApiError, apiFetch } from './client'

export type User = { id: string; name: string; email: string }

export async function fetchMe(): Promise<User | null> {
  try {
    return await apiFetch<User>('/api/auth/me')
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export function register(input: { name: string; email: string; password: string }): Promise<User> {
  return apiFetch<User>('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
}

export function login(input: { email: string; password: string }): Promise<void> {
  return apiFetch<void>('/api/auth/login', {
    method: 'POST',
    body: new URLSearchParams(input),
  })
}

export function logout(): Promise<void> {
  return apiFetch<void>('/api/auth/logout', { method: 'POST' })
}
