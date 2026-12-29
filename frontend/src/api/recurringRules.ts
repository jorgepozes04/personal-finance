import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type RecurringRule = components['schemas']['RecurringRuleResponse']
export type RecurringRuleInput = components['schemas']['RecurringRuleRequest']
export type UpdateRecurringRuleInput = components['schemas']['UpdateRecurringRuleRequest']

export function fetchRecurringRules(): Promise<RecurringRule[]> {
  return apiFetch<RecurringRule[]>('/api/recurring-rules')
}

export function fetchRecurringRule(id: string): Promise<RecurringRule> {
  return apiFetch<RecurringRule>(`/api/recurring-rules/${encodeURIComponent(id)}`)
}

export function createRecurringRule(input: RecurringRuleInput): Promise<RecurringRule> {
  return sendJson<RecurringRule>('POST', '/api/recurring-rules', input)
}

export function updateRecurringRule(id: string, input: UpdateRecurringRuleInput): Promise<RecurringRule> {
  return sendJson<RecurringRule>('PUT', `/api/recurring-rules/${encodeURIComponent(id)}`, input)
}

export function deleteRecurringRule(id: string): Promise<void> {
  return apiFetch<void>(`/api/recurring-rules/${encodeURIComponent(id)}`, { method: 'DELETE' })
}
