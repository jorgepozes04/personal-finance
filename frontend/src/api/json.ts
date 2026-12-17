import { apiFetch } from './client'

export function sendJson<T>(method: 'POST' | 'PUT', path: string, body: unknown): Promise<T> {
  return apiFetch<T>(path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}
