import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { isNotFound, isStaleVersion } from '../../api/client'
import { fetchCard, fetchCards } from '../../api/cards'

const STALE_AFTER_CHANGE = [['cards'], ['card']]

// The screens offer their own "Tentar novamente".
export function useCards() {
  return useQuery({ queryKey: ['cards'], queryFn: fetchCards, retry: false })
}

// Not cached after the form closes, for the same reason as useRecurringRule.
export function useCard(id: string) {
  return useQuery({
    queryKey: ['card', id],
    queryFn: () => fetchCard(id),
    retry: false,
    gcTime: 0,
  })
}

export function useCardMutation<TInput>(save: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient()
  // Returned, so the mutation stays pending until the screens are up to date.
  const refresh = () =>
    Promise.all(STALE_AFTER_CHANGE.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
  return useMutation({
    mutationFn: save,
    onSuccess: refresh,
    // A 404 means the card is already gone and a stale version that it changed, so what is on screen is outdated.
    onError: (error) => (isNotFound(error) || isStaleVersion(error) ? refresh() : undefined),
  })
}
