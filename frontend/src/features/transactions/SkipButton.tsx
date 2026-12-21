import { Button } from '@/components/ui/button'
import { skipTransaction, unskipTransaction, type Transaction } from '../../api/transactions'
import type { StartWrite } from './TransactionRow'

type Props = {
  transaction: Transaction
  busy: boolean
  onWrite: StartWrite
}

// For an occurrence of a recurring rule that is not settled.
export function SkipButton({ transaction, busy, onWrite }: Props) {
  const skipped = transaction.status === 'SKIPPED'
  const action = skipped ? 'Reativar' : 'Pular'
  const send = skipped ? unskipTransaction : skipTransaction
  return (
    <Button
      variant="outline"
      size="sm"
      disabled={busy}
      aria-label={`${action} ${transaction.description}`}
      onClick={(event) => onWrite(() => send(transaction.id), event.currentTarget)}
    >
      {action}
    </Button>
  )
}
