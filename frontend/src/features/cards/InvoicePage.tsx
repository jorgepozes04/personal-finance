import { useRef } from 'react'
import { Link, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { isNotFound } from '../../api/client'
import { errorMessage } from '../../api/errorMessage'
import { INVOICE_STATUS, type InvoiceDetail } from '../../api/invoices'
import { RefreshError } from '../../components/RefreshError'
import { formatDate, formatMonth } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { InvoicePayment } from './InvoicePayment'
import { useInvoice } from './useInvoices'

function BackLink() {
  return (
    <Link to="/cartoes" className="underline underline-offset-4">
      Voltar aos cartões
    </Link>
  )
}

function InvoiceDetails({ invoice, refreshFailed, onRetry }: { invoice: InvoiceDetail; refreshFailed: boolean; onRetry: () => void }) {
  const title = useRef<HTMLHeadingElement>(null)

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 ref={title} tabIndex={-1} className="break-words text-2xl font-semibold outline-none">
          Fatura de {formatMonth(invoice.dueMonth)}
        </h1>
        <Link to={`/cartoes/${invoice.cardId}`} className="underline underline-offset-4">
          {invoice.cardName}
        </Link>
      </div>
      {refreshFailed && <RefreshError onRetry={onRetry} focusAfter={title} />}
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 rounded-lg border bg-white p-4">
        <div>
          <p className="text-muted-foreground">Vence em {formatDate(invoice.dueOn)}</p>
          <p className="text-muted-foreground">{INVOICE_STATUS[invoice.status]}</p>
        </div>
        <p data-testid="invoice-total" className="text-xl font-semibold">{formatAmount(invoice.total)}</p>
      </div>
      <InvoicePayment invoice={invoice} />
      <h2 className="text-lg font-semibold">Compras</h2>
      {invoice.installments.length === 0 ? (
        <p className="py-3 text-muted-foreground">Nenhuma compra nesta fatura.</p>
      ) : (
        <ul className="divide-y">
          {invoice.installments.map((installment) => (
            <li
              key={`${installment.purchaseId}-${installment.number}`}
              className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3"
            >
              <div className="min-w-0 flex-1 basis-48">
                <Link
                  to={`/compras/${installment.purchaseId}`}
                  className="break-words font-medium underline-offset-4 hover:underline"
                >
                  {installment.description}
                </Link>
                <p className="break-words text-muted-foreground">
                  Parcela {installment.number} de {installment.count} · {formatDate(installment.purchasedOn)} ·{' '}
                  {installment.category.name}
                </p>
              </div>
              <p className="font-medium">{formatAmount(installment.amount)}</p>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

export function InvoicePage() {
  const { id = '' } = useParams()
  const { data, error, isPending, isRefetchError, refetch } = useInvoice(id)

  if (data) {
    return <InvoiceDetails key={data.id} invoice={data} refreshFailed={isRefetchError} onRetry={() => void refetch()} />
  }
  if (isPending) return <p role="status">Carregando...</p>
  if (isNotFound(error)) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">{errorMessage(error)}</p>
        <BackLink />
      </div>
    )
  }
  return (
    <div className="flex flex-col items-start gap-4">
      <p role="alert">Não foi possível carregar a fatura.</p>
      <Button onClick={() => void refetch()}>Tentar novamente</Button>
    </div>
  )
}
