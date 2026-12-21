import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { ApiError, isNotFound } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import type { Transaction } from '../../api/transactions'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { formatDate } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { SettlementButton } from './SettlementButton'
import { SkipButton } from './SkipButton'
import { useTransactionMutation } from './useTransactions'

// Sends a request of the row. The focus goes to `button` when it is over, or to
// `buttonOnError` if it fails.
export type StartWrite = (
  send: () => Promise<Transaction>,
  button: HTMLButtonElement | null,
  buttonOnError?: HTMLButtonElement | null,
) => void

type Props = {
  transaction: Transaction
  // The transaction no longer exists: its row goes away, so the page shows the message.
  onMissing: (message: string) => void
}

function situation(transaction: Transaction) {
  if (transaction.status === 'SKIPPED') return 'Pulado'
  if (transaction.status === 'PENDING' || !transaction.settledOn) return 'Pendente'
  const verb = transaction.category.type === 'INCOME' ? 'Recebido' : 'Pago'
  return `${verb} em ${formatDate(transaction.settledOn)}`
}

export function TransactionRow({ transaction, onMissing }: Props) {
  const row = useRef<HTMLLIElement>(null)
  const focusNext = useRef<HTMLButtonElement>(null)
  const focused = useRef<HTMLButtonElement>(null)
  const [choosingDate, setChoosingDate] = useState(false)
  // One mutation for all the buttons, so two requests never run together. It lives here because
  // the message must survive the button that caused it: a 409 changes which buttons there are.
  const change = useTransactionMutation(
    (send: () => Promise<Transaction>) => send(),
    (error) => onMissing(errorMessage(error)),
  )

  // The refreshed list can be rendered just after the request is over, and take away the button
  // that got the focus: a skipped month without a rule loses "Reativar" for good.
  useEffect(() => {
    const button = focused.current
    focused.current = null
    if (button && !button.isConnected && document.activeElement === document.body) {
      row.current?.querySelector('button')?.focus()
    }
  }, [transaction])
  // Like useRestoreFocus, but the button may have given its place to another one.
  useEffect(() => {
    const button = focusNext.current
    if (change.isPending || !button) return
    focusNext.current = null
    const target = button.isConnected ? button : row.current?.querySelector('button')
    target?.focus()
    focused.current = target ?? null
  }, [change.isPending])
  // After the one above, so that a refused date takes the focus from the button.
  useFocusFirstInvalid(row, change.error)

  const income = transaction.category.type === 'INCOME'
  const dateFormShown = choosingDate && transaction.status === 'PENDING'
  const fieldErrors = change.error instanceof ApiError ? change.error.fieldErrors : {}
  const general = isNotFound(change.error)
    ? undefined
    : generalError(change.error, dateFormShown ? ['settledOn'] : [])

  function handleDateForm(open: boolean) {
    change.reset()
    setChoosingDate(open)
  }

  const write: StartWrite = (send, button, buttonOnError = button) => {
    change.mutate(send, {
      onSuccess: () => {
        focusNext.current = button
        setChoosingDate(false)
      },
      // After a 404 the page moves the focus to its title.
      onError: (error) => {
        if (!isNotFound(error)) focusNext.current = buttonOnError
      },
    })
  }

  const skip: StartWrite = (send, button) => {
    setChoosingDate(false)
    write(send, button)
  }

  return (
    <li ref={row} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3">
      <div className="min-w-0 flex-1 basis-48">
        <Link to={`/lancamentos/${transaction.id}`} className="break-words font-medium underline-offset-4 hover:underline">
          {transaction.description}
        </Link>
        <p className="break-words text-muted-foreground">
          <span>{income ? 'Entrada' : 'Saída'}</span> · <span>{transaction.category.name}</span>
          {transaction.ruleId && <> · <span>Fixo</span></>}
        </p>
      </div>
      <div className="text-right">
        <p className="font-medium">{formatAmount(transaction.amount)}</p>
        <p className="text-muted-foreground">{formatDate(transaction.dueOn)}</p>
      </div>
      <p className="basis-full text-muted-foreground sm:basis-auto">{situation(transaction)}</p>
      {(transaction.status === 'SKIPPED' || (transaction.status === 'PENDING' && transaction.ruleId)) && (
        <SkipButton transaction={transaction} busy={change.isPending} onWrite={skip} />
      )}
      {transaction.status !== 'SKIPPED' && (
        <SettlementButton
          transaction={transaction}
          busy={change.isPending}
          formShown={dateFormShown}
          refusedDate={fieldErrors.settledOn}
          onFormShown={handleDateForm}
          onWrite={write}
        />
      )}
      {general && <p role="alert" className="basis-full text-red-700">{general}</p>}
    </li>
  )
}
