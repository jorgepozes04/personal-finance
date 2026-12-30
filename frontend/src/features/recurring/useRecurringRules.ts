import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { isNotFound, isStaleVersion, isUncertainWrite } from '../../api/client'
import { fetchRecurringRule, fetchRecurringRules } from '../../api/recurringRules'

// Saving or deleting a rule also creates, changes or removes its transactions.
const STALE_AFTER_CHANGE = [['recurring-rules'], ['recurring-rule'], ['transactions'], ['transaction']]

export function useRecurringRules() {
  return useQuery({ queryKey: ['recurring-rules'], queryFn: fetchRecurringRules })
}

// Not cached after the form closes, for the same reason as useTransaction.
export function useRecurringRule(id: string) {
  return useQuery({
    queryKey: ['recurring-rule', id],
    queryFn: () => fetchRecurringRule(id),
    gcTime: 0,
  })
}

export function useRecurringRuleMutation<TInput>(save: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient()
  // Returned, so the mutation stays pending until the screens are up to date.
  const refresh = () =>
    Promise.all(STALE_AFTER_CHANGE.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
  return useMutation({
    mutationFn: save,
    onSuccess: refresh,
    // A 404 means the rule is already gone and a stale version that it changed, so what is on screen is outdated.
    // After a write without a response it may be.
    onError: (error) =>
      isNotFound(error) || isStaleVersion(error) || isUncertainWrite(error) ? refresh() : undefined,
  })
}
