import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { ApiError, isNotFound } from '../../api/client'
import { fetchCardInvoices, fetchInvoice, fetchInvoices } from '../../api/invoices'

// A purchase or a payment changes the card's available limit, its invoices and the purchases in them.
const STALE_AFTER_CHANGE = [['cards'], ['card'], ['invoices'], ['invoice'], ['purchase']]

// Returned, so a mutation stays pending until the screens are up to date.
export function refreshCardData(queryClient: QueryClient) {
  return Promise.all(STALE_AFTER_CHANGE.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
}

// The screens offer their own "Tentar novamente".
export function useCardInvoices(cardId: string) {
  return useQuery({
    queryKey: ['invoices', 'card', cardId],
    queryFn: () => fetchCardInvoices(cardId),
    retry: false,
  })
}

// The invoices due in a month, of all cards.
export function useInvoices(month: string) {
  return useQuery({ queryKey: ['invoices', month], queryFn: () => fetchInvoices(month), retry: false })
}

// Not cached after the screen closes, so that a payment screen never starts from an old copy.
export function useInvoice(id: string) {
  return useQuery({ queryKey: ['invoice', id], queryFn: () => fetchInvoice(id), retry: false, gcTime: 0 })
}

// A 404 means the invoice is gone and a 409 that its state is another one, so what is on screen
// is outdated.
export function useInvoiceMutation<TInput>(save: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: save,
    onSuccess: () => refreshCardData(queryClient),
    onError: (error) =>
      isNotFound(error) || (error instanceof ApiError && error.status === 409)
        ? refreshCardData(queryClient)
        : undefined,
  })
}
