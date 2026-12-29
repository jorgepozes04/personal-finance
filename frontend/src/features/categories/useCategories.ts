import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchCategories, type Category } from '../../api/categories'
import { isStaleVersion } from '../../api/client'

export const CATEGORIES_KEY = ['categories']

// Transactions and recurring rules carry their category, so they are stale whenever a category changes.
const STALE_AFTER_CHANGE = [CATEGORIES_KEY, ['transactions'], ['transaction'], ['recurring-rules'], ['recurring-rule']]

export function useCategories() {
  // The screen offers its own "Tentar novamente".
  return useQuery({ queryKey: CATEGORIES_KEY, queryFn: fetchCategories, retry: false })
}

export function useCategoryMutation<TInput>(save: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient()
  // Returned, so the mutation stays pending until the screens are up to date.
  const refresh = () =>
    Promise.all(STALE_AFTER_CHANGE.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
  return useMutation({
    mutationFn: save,
    onSuccess: refresh,
    // Changed elsewhere, so what is on screen is outdated.
    onError: (error) => (isStaleVersion(error) ? refresh() : undefined),
  })
}

// Active categories of the type, plus the one the record already uses even if archived.
export function categoryOptions(categories: Category[], kind: Category['type'], current?: Category) {
  return categories.filter(
    (category) => category.type === kind && (!category.archived || category.id === current?.id),
  )
}
