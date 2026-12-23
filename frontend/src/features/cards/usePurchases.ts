import { useQuery } from '@tanstack/react-query'
import { fetchPurchase } from '../../api/purchases'
import { useInvoiceMutation } from './useInvoices'

// Not cached after the form closes: it fills its fields only once, so opening it from an old
// copy would save old values over newer ones.
export function usePurchase(id: string) {
  return useQuery({
    queryKey: ['purchase', id],
    queryFn: () => fetchPurchase(id),
    retry: false,
    gcTime: 0,
  })
}

// Writing a purchase invalidates the cards and the invoices as well.
export const usePurchaseMutation = useInvoiceMutation
