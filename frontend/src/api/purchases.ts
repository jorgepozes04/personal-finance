import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type Purchase = components['schemas']['PurchaseResponse']
export type PurchaseInput = components['schemas']['PurchaseRequest']
export type UpdatePurchaseInput = components['schemas']['UpdatePurchaseRequest']

export function fetchPurchase(id: string): Promise<Purchase> {
  return apiFetch<Purchase>(`/api/purchases/${encodeURIComponent(id)}`)
}

export function createPurchase(input: PurchaseInput): Promise<Purchase> {
  return sendJson<Purchase>('POST', '/api/purchases', input)
}

export function updatePurchase(id: string, input: UpdatePurchaseInput): Promise<Purchase> {
  return sendJson<Purchase>('PUT', `/api/purchases/${encodeURIComponent(id)}`, input)
}

export function deletePurchase(id: string): Promise<void> {
  return apiFetch<void>(`/api/purchases/${encodeURIComponent(id)}`, { method: 'DELETE' })
}
