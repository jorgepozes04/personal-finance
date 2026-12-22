import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { INVOICE_STATUS } from '../../api/invoices'
import { formatDate } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { useInvoices } from '../cards/useInvoices'

// The invoices due in the month, apart from the transactions: the expense is the invoice, and
// it is paid on its own page. A failure here never hides the transactions.
export function MonthInvoices({ month }: { month: string }) {
  const { data: invoices, isPending, refetch } = useInvoices(month)

  if (isPending) return <p role="status">Carregando faturas...</p>
  if (!invoices) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar as faturas.</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  }
  if (invoices.length === 0) return null

  return (
    <section aria-labelledby="month-invoices" className="flex flex-col gap-1">
      <h2 id="month-invoices" className="text-lg font-semibold">Faturas</h2>
      <ul className="divide-y">
        {invoices.map((invoice) => (
          <li key={invoice.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3">
            <div className="min-w-0 flex-1 basis-48">
              <Link to={`/faturas/${invoice.id}`} className="break-words font-medium underline-offset-4 hover:underline">
                {invoice.cardName}
              </Link>
              <p className="text-muted-foreground">Vence {formatDate(invoice.dueOn)}</p>
            </div>
            <div className="text-right">
              <p className="font-medium">{formatAmount(invoice.total)}</p>
              <p className="text-muted-foreground">{INVOICE_STATUS[invoice.status]}</p>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
