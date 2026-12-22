import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type Card = components['schemas']['CardResponse']
export type CreateCardInput = components['schemas']['CardRequest']
export type UpdateCardInput = components['schemas']['UpdateCardRequest']

export function fetchCards(): Promise<Card[]> {
  return apiFetch<Card[]>('/api/cards')
}

export function fetchCard(id: string): Promise<Card> {
  return apiFetch<Card>(`/api/cards/${encodeURIComponent(id)}`)
}

export function createCard(input: CreateCardInput): Promise<Card> {
  return sendJson<Card>('POST', '/api/cards', input)
}

export function updateCard(id: string, input: UpdateCardInput): Promise<Card> {
  return sendJson<Card>('PUT', `/api/cards/${encodeURIComponent(id)}`, input)
}

export function deleteCard(id: string): Promise<void> {
  return apiFetch<void>(`/api/cards/${encodeURIComponent(id)}`, { method: 'DELETE' })
}
