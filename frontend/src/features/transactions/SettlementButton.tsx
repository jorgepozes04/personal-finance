import { Button } from '@/components/ui/button'
import { errorMessage, generalError } from '../../api/errorMessage'
import { settleTransaction, unsettleTransaction, type Transaction } from '../../api/transactions'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { today } from '../../lib/dates'
import { isNotFound, useTransactionMutation } from './useTransactions'

type Props = {
  transaction: Transaction
  // The transaction no longer exists: its row goes away, so the page shows the message.
  onMissing: (message: string) => void
}

export function SettlementButton({ transaction, onMissing }: Props) {
  const pending = transaction.status === 'PENDING'
  const income = transaction.category.type === 'INCOME'
  const change = useTransactionMutation(
    () => (pending ? settleTransaction(transaction.id, today()) : unsettleTransaction(transaction.id)),
    (error) => onMissing(errorMessage(error)),
  )
  const { ref, remember } = useRestoreFocus<HTMLButtonElement>(change.isPending)
  const action = pending ? (income ? 'Marcar como recebido' : 'Marcar como pago') : 'Desfazer'

  return (
    <>
      <Button
        ref={ref}
        variant="outline"
        size="sm"
        disabled={change.isPending}
        aria-label={`${action} ${transaction.description}`}
        onClick={() => {
          remember()
          change.mutate()
        }}
      >
        {action}
      </Button>
      {change.isError && !isNotFound(change.error) && (
        <p role="alert" className="basis-full text-red-700">{generalError(change.error, [])}</p>
      )}
    </>
  )
}
