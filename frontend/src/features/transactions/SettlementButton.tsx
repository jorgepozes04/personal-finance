import { useEffect, useRef, useState, type SubmitEvent } from 'react'
import { Button } from '@/components/ui/button'
import { settleTransaction, unsettleTransaction, type Transaction } from '../../api/transactions'
import { FormField } from '../../components/FormField'
import { INVALID_DATE, today } from '../../lib/dates'
import type { StartWrite } from './TransactionRow'

type Props = {
  transaction: Transaction
  busy: boolean
  // Asks for the date. It is only shown while the transaction is pending.
  formShown: boolean
  refusedDate?: string
  // Also forgets the last error of the row.
  onFormShown: (shown: boolean) => void
  onWrite: StartWrite
}

export function SettlementButton({ transaction, busy, formShown, refusedDate, onFormShown, onWrite }: Props) {
  const pending = transaction.status === 'PENDING'
  const income = transaction.category.type === 'INCOME'
  const [dateError, setDateError] = useState<string>()
  const form = useRef<HTMLFormElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const confirm = useRef<HTMLButtonElement>(null)

  const action = pending ? (income ? 'Marcar como recebido' : 'Marcar como pago') : 'Desfazer'

  useEffect(() => {
    if (formShown) form.current?.querySelector('input')?.focus()
  }, [formShown])

  function close() {
    onFormShown(false)
    trigger.current?.focus()
  }

  function handleTrigger() {
    if (formShown) {
      close()
    } else if (pending) {
      setDateError(undefined)
      onFormShown(true)
    } else {
      onFormShown(false)
      onWrite(() => unsettleTransaction(transaction.id), trigger.current)
    }
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const date = String(new FormData(event.currentTarget).get('settledOn'))
    // The browser gives an empty value for a half-typed date as well.
    if (date === '') {
      setDateError(INVALID_DATE)
      event.currentTarget.querySelector('input')?.focus()
      return
    }
    onWrite(() => settleTransaction(transaction.id, date), trigger.current, confirm.current)
  }

  return (
    <>
      <Button
        ref={trigger}
        variant="outline"
        size="sm"
        disabled={busy}
        aria-expanded={pending ? formShown : undefined}
        aria-label={`${action} ${transaction.description}`}
        onClick={handleTrigger}
      >
        {action}
      </Button>
      {formShown && (
        <form
          ref={form}
          noValidate
          aria-label={`${action} ${transaction.description}`}
          onSubmit={handleSubmit}
          className="flex basis-full flex-col gap-3 rounded-lg border p-4"
        >
          <FormField
            label={income ? 'Data do recebimento' : 'Data do pagamento'}
            name="settledOn"
            type="date"
            max={today()}
            defaultValue={today()}
            error={dateError ?? refusedDate}
            onChange={() => setDateError(undefined)}
          />
          <div className="flex flex-wrap gap-2">
            <Button ref={confirm} type="submit" disabled={busy}>Confirmar</Button>
            <Button type="button" variant="outline" disabled={busy} onClick={close}>Cancelar</Button>
          </div>
        </form>
      )}
    </>
  )
}
