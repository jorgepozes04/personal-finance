import { useRef } from 'react'
import { Link, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { isNotFound } from '../../api/client'
import { errorMessage } from '../../api/errorMessage'
import type { Card } from '../../api/cards'
import { INVOICE_STATUS, type Invoice } from '../../api/invoices'
import { RefreshError } from '../../components/RefreshError'
import { formatDate, formatMonth } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { useCardInvoices } from './useInvoices'
import { useCard } from './useCards'

const buttonLink =
  'inline-flex h-9 items-center rounded-md px-3 text-sm font-medium'

function BackLink() {
  return (
    <Link to="/cartoes" className="underline underline-offset-4">
      Voltar aos cartões
    </Link>
  )
}

function InvoiceList({ invoices }: { invoices: Invoice[] }) {
  return (
    <ul className="divide-y">
      {invoices.map((invoice) => (
        <li key={invoice.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3">
          <div className="min-w-0 flex-1 basis-48">
            <Link to={`/faturas/${invoice.id}`} className="break-words font-medium underline-offset-4 hover:underline">
              Fatura de {formatMonth(invoice.dueMonth)}
            </Link>
            <p className="text-muted-foreground">Vence {formatDate(invoice.dueOn)}</p>
          </div>
          <div className="text-right">
            <p>{formatAmount(invoice.total)}</p>
            <p className="text-muted-foreground">{INVOICE_STATUS[invoice.status]}</p>
          </div>
        </li>
      ))}
    </ul>
  )
}

function Invoices({ cardId }: { cardId: string }) {
  const { data: invoices, isPending, isRefetchError, refetch } = useCardInvoices(cardId)
  const title = useRef<HTMLHeadingElement>(null)

  return (
    <>
      <h2 ref={title} tabIndex={-1} className="text-lg font-semibold">Faturas</h2>
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      <InvoicesContent invoices={invoices} isPending={isPending} onRetry={() => void refetch()} />
    </>
  )
}

type ContentProps = { invoices?: Invoice[]; isPending: boolean; onRetry: () => void }

function InvoicesContent({ invoices, isPending, onRetry }: ContentProps) {
  if (isPending) return <p role="status">Carregando faturas...</p>
  if (!invoices) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar as faturas.</p>
        <Button onClick={onRetry}>Tentar novamente</Button>
      </div>
    )
  }
  if (invoices.length === 0) return <p className="py-3 text-muted-foreground">Nenhuma compra neste cartão.</p>

  const unpaid = invoices.filter((invoice) => invoice.status !== 'PAID')
  const paid = invoices.filter((invoice) => invoice.status === 'PAID')
  return (
    <>
      {unpaid.length === 0 ? (
        <p className="py-3 text-muted-foreground">Nenhuma fatura em aberto.</p>
      ) : (
        <InvoiceList invoices={unpaid} />
      )}
      {paid.length > 0 && (
        <section aria-label="Pagas">
          <details>
            <summary className="cursor-pointer text-lg font-semibold">Pagas ({paid.length})</summary>
            <InvoiceList invoices={paid} />
          </details>
        </section>
      )}
    </>
  )
}

type DetailsProps = { card: Card; refreshFailed: boolean; onRetry: () => void }

function CardDetails({ card, refreshFailed, onRetry }: DetailsProps) {
  const title = useRef<HTMLHeadingElement>(null)

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 ref={title} tabIndex={-1} className="break-words text-2xl font-semibold outline-none">{card.name}</h1>
        <BackLink />
      </div>
      {refreshFailed && <RefreshError onRetry={onRetry} focusAfter={title} />}
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 rounded-lg border bg-white p-4">
        <div>
          <p>Limite {formatAmount(card.limit)}</p>
          <p className="text-muted-foreground">Disponível {formatAmount(card.availableLimit)}</p>
        </div>
        <p className="text-muted-foreground">Fecha dia {card.closingDay} · vence dia {card.dueDay}</p>
      </div>
      <div className="flex flex-wrap items-center gap-2">
        {card.archived ? (
          <p className="text-muted-foreground">Cartão arquivado.</p>
        ) : (
          <Link
            to={`/compras/nova?cartao=${encodeURIComponent(card.id)}`}
            className={`${buttonLink} bg-primary text-primary-foreground hover:bg-primary/80`}
          >
            Nova compra
          </Link>
        )}
        <Link to={`/cartoes/${card.id}/editar`} className={`${buttonLink} border hover:bg-muted`}>
          Editar cartão
        </Link>
      </div>
      <Invoices cardId={card.id} />
    </div>
  )
}

export function CardPage() {
  const { id = '' } = useParams()
  const { data, error, isPending, isRefetchError, refetch } = useCard(id)

  if (data) {
    return <CardDetails key={data.id} card={data} refreshFailed={isRefetchError} onRetry={() => void refetch()} />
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
      <p role="alert">Não foi possível carregar o cartão.</p>
      <Button onClick={() => void refetch()}>Tentar novamente</Button>
    </div>
  )
}
