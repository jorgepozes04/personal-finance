import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, isNotFound, isUncertainWrite } from '../../api/client'
import { fetchTransaction, fetchTransactions } from '../../api/transactions'

export function useTransactions(month: string) {
  return useQuery({ queryKey: ['transactions', month], queryFn: () => fetchTransactions(month) })
}

// Not cached after the form closes: it fills its fields only once, so opening it from an old
// copy would save old values over newer ones.
export function useTransaction(id: string) {
  return useQuery({
    queryKey: ['transaction', id],
    queryFn: () => fetchTransaction(id),
    gcTime: 0,
  })
}

// Every write invalidates both prefixes, since a month list and a single transaction can show
// the same data. `onMissing` runs after a 404 once the screens were refreshed, even if the
// component that started the request is already gone.
export function useTransactionMutation<TInput>(
  save: (input: TInput) => Promise<unknown>,
  onMissing?: (error: unknown) => void,
) {
  const queryClient = useQueryClient()
  // Returned, so the mutation stays pending until the screens are up to date.
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['transactions'] }),
      queryClient.invalidateQueries({ queryKey: ['transaction'] }),
    ])
  return useMutation({
    mutationFn: save,
    onSuccess: refresh,
    // A 404 means the transaction is already gone and a 409 that its state is another one, so
    // what is on screen is outdated. After a write without a response it may be.
    onError: async (error) => {
      const missing = isNotFound(error)
      const conflict = error instanceof ApiError && error.status === 409
      if (!missing && !conflict && !isUncertainWrite(error)) return
      await refresh()
      if (missing) onMissing?.(error)
    },
  })
}
