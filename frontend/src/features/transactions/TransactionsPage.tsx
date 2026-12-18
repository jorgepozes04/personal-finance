import { useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Transaction } from '../../api/transactions'
import { RefreshError } from '../../components/RefreshError'
import { currentMonth, formatDate, isMonth } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { MonthPicker } from './MonthPicker'
import { SettlementButton } from './SettlementButton'
import { useTransactions } from './useTransactions'

function situation(transaction: Transaction) {
  if (transaction.status === 'PENDING' || !transaction.settledOn) return 'Pendente'
  const verb = transaction.category.type === 'INCOME' ? 'Recebido' : 'Pago'
  return `${verb} em ${formatDate(transaction.settledOn)}`
}

function TransactionRow({ transaction, onMissing }: { transaction: Transaction; onMissing: (message: string) => void }) {
  const income = transaction.category.type === 'INCOME'
  return (
    <li className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3">
      <div className="min-w-0 flex-1 basis-48">
        <Link to={`/lancamentos/${transaction.id}`} className="break-words font-medium underline-offset-4 hover:underline">
          {transaction.description}
        </Link>
        <p className="break-words text-muted-foreground">
          <span>{income ? 'Entrada' : 'Saída'}</span> · <span>{transaction.category.name}</span>
        </p>
      </div>
      <div className="text-right">
        <p className="font-medium">{formatAmount(transaction.amount)}</p>
        <p className="text-muted-foreground">{formatDate(transaction.dueOn)}</p>
      </div>
      <p className="basis-full text-muted-foreground sm:basis-auto">{situation(transaction)}</p>
      <SettlementButton transaction={transaction} onMissing={onMissing} />
    </li>
  )
}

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
      <MonthPicker month={month} titleRef={title} />
      {missing?.month === month && <p role="alert" className="text-red-700">{missing.message}</p>}
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      {content}
    </div>
  )
}
