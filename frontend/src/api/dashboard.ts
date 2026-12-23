import { apiFetch } from './client'
import type { components } from './schema'

export type Summary = components['schemas']['SummaryResponse']
export type Agenda = components['schemas']['AgendaResponse']
export type AgendaItem = components['schemas']['AgendaItemResponse']
export type EvolutionMonth = components['schemas']['EvolutionMonthResponse']
export type CategoryExpense = components['schemas']['CategoryExpenseResponse']

export function fetchSummary(month: string): Promise<Summary> {
  return apiFetch<Summary>(`/api/dashboard/summary?month=${encodeURIComponent(month)}`)
}

export function fetchAgenda(): Promise<Agenda> {
  return apiFetch<Agenda>('/api/dashboard/agenda')
}

export function fetchEvolution(month: string): Promise<EvolutionMonth[]> {
  return apiFetch<EvolutionMonth[]>(`/api/dashboard/evolution?month=${encodeURIComponent(month)}`)
}

export function fetchCategoryExpenses(month: string): Promise<CategoryExpense[]> {
  return apiFetch<CategoryExpense[]>(`/api/dashboard/categories?month=${encodeURIComponent(month)}`)
}
