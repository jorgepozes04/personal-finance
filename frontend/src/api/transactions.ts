import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type Transaction = components['schemas']['TransactionResponse']
export type CreateTransactionInput = components['schemas']['CreateTransactionRequest']
export type UpdateTransactionInput = components['schemas']['UpdateTransactionRequest']

export function fetchTransactions(month: string): Promise<Transaction[]> {
  return apiFetch<Transaction[]>(`/api/transactions?month=${encodeURIComponent(month)}`)
}

export function fetchTransaction(id: string): Promise<Transaction> {
  return apiFetch<Transaction>(`/api/transactions/${encodeURIComponent(id)}`)
}

export function createTransaction(input: CreateTransactionInput): Promise<Transaction> {
  return sendJson<Transaction>('POST', '/api/transactions', input)
}

export function updateTransaction(id: string, input: UpdateTransactionInput): Promise<Transaction> {
  return sendJson<Transaction>('PUT', `/api/transactions/${encodeURIComponent(id)}`, input)
}

export function deleteTransaction(id: string): Promise<void> {
  return apiFetch<void>(`/api/transactions/${encodeURIComponent(id)}`, { method: 'DELETE' })
}

export function settleTransaction(id: string, settledOn: string): Promise<Transaction> {
  return sendJson<Transaction>('PUT', `/api/transactions/${encodeURIComponent(id)}/settlement`, { settledOn })
}

export function skipTransaction(id: string): Promise<Transaction> {
  return apiFetch<Transaction>(`/api/transactions/${encodeURIComponent(id)}/skip`, { method: 'PUT' })
}

export function unskipTransaction(id: string): Promise<Transaction> {
  return apiFetch<Transaction>(`/api/transactions/${encodeURIComponent(id)}/skip`, { method: 'DELETE' })
}

export function unsettleTransaction(id: string): Promise<Transaction> {
  return apiFetch<Transaction>(`/api/transactions/${encodeURIComponent(id)}/settlement`, { method: 'DELETE' })
}
