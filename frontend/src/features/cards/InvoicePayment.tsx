import { useEffect, useRef, useState, type SubmitEvent } from 'react'
import { Button } from '@/components/ui/button'
import { ApiError } from '../../api/client'
import { generalError } from '../../api/errorMessage'
import { payInvoice, unpayInvoice, type InvoiceDetail } from '../../api/invoices'
import { DateField } from '../../components/DateField'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { formatDate, INVALID_DATE, parseDate, today } from '../../lib/dates'
import { useInvoiceMutation } from './useInvoices'

// Asks the date of the payment, like the settlement of a transaction. An invoice that has not
// closed cannot be paid, so nothing is offered. The API refuses a date before the closing.
export function InvoicePayment({ invoice }: { invoice: InvoiceDetail }) {
  const paid = invoice.status === 'PAID'
  const [choosing, setChoosing] = useState(false)
  const [dateError, setDateError] = useState<string>()
  const form = useRef<HTMLFormElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const confirm = useRef<HTMLButtonElement>(null)
  const focusNext = useRef<HTMLButtonElement>(null)
  const change = useInvoiceMutation((send: () => Promise<unknown>) => send())

  // After the request, as the button was disabled and lost the focus. The button stays in place
  // when the invoice changes, only its name does.
  useEffect(() => {
    const button = focusNext.current
    if (change.isPending || !button) return
    focusNext.current = null
    button.focus()
  }, [change.isPending])
  // After the one above, so that a refused date takes the focus from the button.
  useFocusFirstInvalid(form, change.error)

  const showForm = choosing && !paid
  const fieldErrors = change.error instanceof ApiError ? change.error.fieldErrors : {}
  const general = generalError(change.error, showForm ? ['paidOn'] : [])

  useEffect(() => {
    if (showForm) form.current?.querySelector('input')?.focus()
  }, [showForm])

  if (invoice.status === 'OPEN') {
    return <p>A fatura fecha em {formatDate(invoice.closingOn)}.</p>
  }

  function write(send: () => Promise<unknown>, onSuccess: HTMLButtonElement | null, onError: HTMLButtonElement | null) {
    change.mutate(send, {
      onSuccess: () => {
        focusNext.current = onSuccess
        setChoosing(false)
      },
      onError: () => {
        focusNext.current = onError
      },
    })
  }

  function close() {
    change.reset()
    setChoosing(false)
    trigger.current?.focus()
  }

  function handleTrigger() {
    if (paid) {
      write(() => unpayInvoice(invoice.id), trigger.current, trigger.current)
    } else if (choosing) {
      close()
    } else {
      change.reset()
      setDateError(undefined)
      setChoosing(true)
    }
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const date = parseDate(String(new FormData(event.currentTarget).get('paidOn')))
    if (date === null) {
      setDateError(INVALID_DATE)
      event.currentTarget.querySelector('input')?.focus()
      return
    }
    write(() => payInvoice(invoice.id, date), trigger.current, confirm.current)
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        {paid && invoice.paidOn && <p>Paga em {formatDate(invoice.paidOn)}</p>}
        <Button
          ref={trigger}
          variant="outline"
          disabled={change.isPending}
          aria-expanded={paid ? undefined : showForm}
          onClick={handleTrigger}
        >
          {paid ? 'Desfazer pagamento' : 'Pagar fatura'}
        </Button>
      </div>
      {showForm && (
        <form
          ref={form}
          noValidate
          aria-label="Pagar fatura"
          onSubmit={handleSubmit}
          className="flex flex-col gap-3 rounded-lg border p-4"
        >
          <DateField
            label="Data do pagamento"
            name="paidOn"
            max={today()}
            date={today()}
            error={dateError ?? fieldErrors.paidOn}
            onEdit={() => setDateError(undefined)}
          />
          <div className="flex flex-wrap gap-2">
            <Button ref={confirm} type="submit" disabled={change.isPending}>Confirmar</Button>
            <Button type="button" variant="outline" disabled={change.isPending} onClick={close}>Cancelar</Button>
          </div>
        </form>
      )}
      {general && <p role="alert" className="text-red-700">{general}</p>}
    </div>
  )
}
