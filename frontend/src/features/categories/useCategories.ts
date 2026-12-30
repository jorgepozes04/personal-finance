import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchCategories, type Category } from '../../api/categories'
import { isStaleVersion, isUncertainWrite } from '../../api/client'

export const CATEGORIES_KEY = ['categories']

// Transactions and recurring rules carry their category, so they are stale whenever a category changes.
const STALE_AFTER_CHANGE = [CATEGORIES_KEY, ['transactions'], ['transaction'], ['recurring-rules'], ['recurring-rule']]

export function useCategories() {
  return useQuery({ queryKey: CATEGORIES_KEY, queryFn: fetchCategories })
}

export function useCategoryMutation<TInput>(save: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient()
  // Returned, so the mutation stays pending until the screens are up to date.
  const refresh = () =>
    Promise.all(STALE_AFTER_CHANGE.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
  return useMutation({
    mutationFn: save,
    onSuccess: refresh,
    // Changed elsewhere, or maybe saved without a response, so what is on screen may be outdated.
    onError: (error) => (isStaleVersion(error) || isUncertainWrite(error) ? refresh() : undefined),
  })
}

// Active categories of the type, plus the one the record already uses even if archived.
export function categoryOptions(categories: Category[], kind: Category['type'], current?: Category) {
  return categories.filter(
    (category) => category.type === kind && (!category.archived || category.id === current?.id),
  )
}
