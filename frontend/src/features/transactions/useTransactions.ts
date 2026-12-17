import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { fetchTransaction, fetchTransactions } from '../../api/transactions'

export function isNotFound(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404
}

// The screens offer their own "Tentar novamente".
export function useTransactions(month: string) {
  return useQuery({ queryKey: ['transactions', month], queryFn: () => fetchTransactions(month), retry: false })
}

export function useTransaction(id: string) {
  return useQuery({ queryKey: ['transaction', id], queryFn: () => fetchTransaction(id), retry: false })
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
    // A 404 means the transaction is already gone, so what is on screen is outdated.
    onError: async (error) => {
      if (!isNotFound(error)) return
      await refresh()
      onMissing?.(error)
    },
  })
}
