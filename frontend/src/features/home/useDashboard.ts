import { useQuery } from '@tanstack/react-query'
import { fetchAgenda, fetchCategoryExpenses, fetchEvolution, fetchSummary } from '../../api/dashboard'

export function useSummary(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'summary', month],
    queryFn: () => fetchSummary(month),
  })
}

export function useAgenda() {
  return useQuery({ queryKey: ['dashboard', 'agenda'], queryFn: fetchAgenda })
}

export function useEvolution(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'evolution', month],
    queryFn: () => fetchEvolution(month),
  })
}

export function useCategoryExpenses(month: string) {
  return useQuery({
    queryKey: ['dashboard', 'categories', month],
    queryFn: () => fetchCategoryExpenses(month),
  })
}
