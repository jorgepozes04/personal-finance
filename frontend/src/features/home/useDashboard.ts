import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { fetchAgenda, fetchCategoryExpenses, fetchEvolution, fetchSummary } from '../../api/dashboard'

// The parts that depend on the month keep showing the previous one while the next loads.
// Each part of the screen offers its own "Tentar novamente", so none of them retries by itself.
export function useSummary(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'summary', month],
    queryFn: () => fetchSummary(month),
    retry: false,
    placeholderData: keepPreviousData,
  })
}

export function useAgenda() {
  return useQuery({ queryKey: ['dashboard', 'agenda'], queryFn: fetchAgenda, retry: false })
}

export function useEvolution(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'evolution', month],
    queryFn: () => fetchEvolution(month),
    retry: false,
    placeholderData: keepPreviousData,
  })
}

export function useCategoryExpenses(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'categories', month],
    queryFn: () => fetchCategoryExpenses(month),
    retry: false,
    placeholderData: keepPreviousData,
  })
}
