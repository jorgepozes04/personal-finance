import { useEffect, useRef, useState, type SubmitEvent } from 'react'
import { Button } from '@/components/ui/button'
import { ApiError, isNotFound } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import { settleTransaction, unsettleTransaction, type Transaction } from '../../api/transactions'
import { FormField } from '../../components/FormField'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { INVALID_DATE, today } from '../../lib/dates'
import { useTransactionMutation } from './useTransactions'

type Props = {
  transaction: Transaction
  // The transaction no longer exists: its row goes away, so the page shows the message.
  onMissing: (message: string) => void
}

export function SettlementButton({ transaction, onMissing }: Props) {
  const pending = transaction.status === 'PENDING'
  const income = transaction.category.type === 'INCOME'
  const [choosing, setChoosing] = useState(false)
  const [dateError, setDateError] = useState<string>()
  const form = useRef<HTMLFormElement>(null)
  // Settles on the given date; null undoes the settlement.
  const change = useTransactionMutation(
    (date: string | null) => (date ? settleTransaction(transaction.id, date) : unsettleTransaction(transaction.id)),
    (error) => onMissing(errorMessage(error)),
  )
  const { ref: trigger, remember: rememberTrigger } = useRestoreFocus<HTMLButtonElement>(change.isPending)
  const { ref: confirm, remember: rememberConfirm } = useRestoreFocus<HTMLButtonElement>(change.isPending)
  // After the two above, so that a refused date takes the focus from the button.
  useFocusFirstInvalid(form, change.error)

  const formShown = choosing && pending
  const action = pending ? (income ? 'Marcar como recebido' : 'Marcar como pago') : 'Desfazer'
  const fieldErrors = change.error instanceof ApiError ? change.error.fieldErrors : {}
  const general = isNotFound(change.error) ? undefined : generalError(change.error, formShown ? ['settledOn'] : [])

  useEffect(() => {
    if (formShown) form.current?.querySelector('input')?.focus()
  }, [formShown])

  function close() {
    change.reset()
    setDateError(undefined)
    setChoosing(false)
    trigger.current?.focus()
  }

  function handleTrigger() {
    if (formShown) {
      close()
    } else if (pending) {
      change.reset()
      setDateError(undefined)
      setChoosing(true)
    } else {
      setChoosing(false)
      rememberTrigger()
      change.mutate(null)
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
    change.mutate(date, {
      onSuccess: () => {
        rememberTrigger()
        setChoosing(false)
      },
      // After a 404 the page moves the focus to its title.
      onError: (error) => {
        if (!isNotFound(error)) rememberConfirm()
      },
    })
  }

  return (
    <>
      <Button
        ref={trigger}
        variant="outline"
        size="sm"
        disabled={change.isPending}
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
            error={dateError ?? fieldErrors.settledOn}
            onChange={() => setDateError(undefined)}
          />
          <div className="flex flex-wrap gap-2">
            <Button ref={confirm} type="submit" disabled={change.isPending}>Confirmar</Button>
            <Button type="button" variant="outline" disabled={change.isPending} onClick={close}>Cancelar</Button>
          </div>
        </form>
      )}
      {general && <p role="alert" className="basis-full text-red-700">{general}</p>}
    </>
  )
}
