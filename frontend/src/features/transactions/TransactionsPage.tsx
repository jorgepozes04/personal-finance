import { useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { MonthPicker } from '../../components/MonthPicker'
import { RefreshError } from '../../components/RefreshError'
import { currentMonth, isMonth } from '../../lib/dates'
import { MonthInvoices } from './MonthInvoices'
import { monthPath } from './paths'
import { TransactionRow } from './TransactionRow'
import { useTransactions } from './useTransactions'

export function TransactionsPage() {
  const [params] = useSearchParams()
  const requested = params.get('mes')
  const month = isMonth(requested) ? requested : currentMonth()
  const { data: transactions, isPending, isRefetchError, refetch } = useTransactions(month)
  const [missing, setMissing] = useState<{ month: string; message: string }>()
  const title = useRef<HTMLHeadingElement>(null)

  function handleMissing(message: string) {
    setMissing({ month, message })
    title.current?.focus()
  }

  let content
  if (isPending) {
    content = <p role="status">Carregando...</p>
  } else if (!transactions) {
    content = (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar os lançamentos.</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  } else if (transactions.length === 0) {
    content = <p className="py-3 text-muted-foreground">Nenhum lançamento neste mês.</p>
  } else {
    content = (
      <ul className="divide-y">
        {transactions.map((transaction) => (
          <TransactionRow key={transaction.id} transaction={transaction} onMissing={handleMissing} />
        ))}
      </ul>
    )
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">Lançamentos</h1>
        <Link
          to="/lancamentos/novo"
          className="inline-flex h-9 items-center rounded-md bg-primary px-3 text-sm font-medium text-primary-foreground hover:bg-primary/80"
        >
          Novo lançamento
        </Link>
      </div>
      <MonthPicker month={month} pathFor={monthPath} titleRef={title} />
      {missing?.month === month && <p role="alert" className="text-red-700">{missing.message}</p>}
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      {content}
      <MonthInvoices month={month} focusAfter={title} />
    </div>
  )
}
