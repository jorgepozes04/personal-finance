import { useId, useRef, useState, type SubmitEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Category } from '../../api/categories'
import { ApiError, isNotFound, isStaleVersion } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import {
  createTransaction,
  deleteTransaction,
  updateTransaction,
  type CreateTransactionInput,
  type Transaction,
} from '../../api/transactions'
import { AmountField } from '../../components/AmountField'
import { DateField } from '../../components/DateField'
import { DeleteSection } from '../../components/DeleteSection'
import { FormField } from '../../components/FormField'
import { StaleVersionNotice } from '../../components/StaleVersionNotice'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { currentMonth, INVALID_DATE, parseDate, today } from '../../lib/dates'
import { INVALID_AMOUNT, parseAmount } from '../../lib/money'
import { CategoryChoice } from '../categories/CategoryChoice'
import { TypeChoice } from '../categories/TypeChoice'
import { categoryOptions, useCategories } from '../categories/useCategories'
import { monthPath } from './paths'
import { useTransaction, useTransactionMutation } from './useTransactions'

type Kind = Category['type']

function BackLink({ to }: { to: string }) {
  return (
    <Link to={to} className="underline underline-offset-4">
      Voltar aos lançamentos
    </Link>
  )
}

function DeleteTransaction({ transaction }: { transaction: Transaction }) {
  const navigate = useNavigate()
  const remove = useTransactionMutation(() => deleteTransaction(transaction.id))
  return (
    <DeleteSection
      question="Excluir este lançamento?"
      onDelete={() => remove.mutateAsync(undefined)}
      onDeleted={() => navigate(monthPath(transaction.dueOn.slice(0, 7)))}
    />
  )
}

function TransactionForm({ transaction, onReload }: { transaction?: Transaction; onReload?: () => void }) {
  const navigate = useNavigate()
  const formRef = useRef<HTMLFormElement>(null)
  const checkboxId = useId()
  const categories = useCategories()
  const [kind, setKind] = useState<Kind>(transaction?.category.type ?? 'EXPENSE')
  const [categoryId, setCategoryId] = useState(transaction?.category.id ?? '')
  const [paid, setPaid] = useState(false)
  const [amountError, setAmountError] = useState<string>()
  const [dueOnError, setDueOnError] = useState<string>()
  const [settledOnError, setSettledOnError] = useState<string>()
  // The record as the form opened it. A background refresh changes the prop, but the fields and the version sent
  // must stay the opened ones until a reload is asked for.
  const [loaded] = useState(transaction)
  const save = useTransactionMutation((input: CreateTransactionInput) =>
    transaction && loaded
      ? updateTransaction(transaction.id, {
          description: input.description,
          amount: input.amount,
          dueOn: input.dueOn,
          categoryId: input.categoryId,
          version: loaded.version,
        })
      : createTransaction(input),
  )
  useFocusFirstInvalid(formRef, save.error)

  const income = kind === 'INCOME'
  const fieldErrors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const categoryShown = categories.isSuccess && categoryOptions(categories.data, kind, transaction?.category).length > 0
  const shownFields = ['description', 'amount', 'dueOn', ...(categoryShown ? ['categoryId'] : []), ...(paid ? ['settledOn'] : [])]
  const general = generalError(save.error, shownFields)
  const month = transaction ? transaction.dueOn.slice(0, 7) : currentMonth()

  function handleKind(next: Kind) {
    setKind(next)
    // A category has a single type, so the chosen one never fits the new type.
    setCategoryId('')
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const amount = parseAmount(String(data.get('amount')))
    const dueOn = parseDate(String(data.get('dueOn')))
    const settledOn = parseDate(String(data.get('settledOn') ?? ''))
    const settledOnMissing = paid && settledOn === null
    setAmountError(amount === null ? INVALID_AMOUNT : undefined)
    setDueOnError(dueOn === null ? INVALID_DATE : undefined)
    setSettledOnError(settledOnMissing ? INVALID_DATE : undefined)
    if (amount === null || dueOn === null || settledOnMissing) {
      const first = amount === null ? 'amount' : dueOn === null ? 'dueOn' : 'settledOn'
      event.currentTarget.querySelector<HTMLElement>(`[name="${first}"]`)?.focus()
      return
    }
    const input: CreateTransactionInput = {
      description: String(data.get('description')),
      amount,
      dueOn,
      categoryId,
    }
    // A pending transaction has no settlement date at all; null would not mean the same.
    if (paid && settledOn !== null) input.settledOn = settledOn
    save.mutate(input, { onSuccess: () => navigate(monthPath(dueOn.slice(0, 7))) })
  }

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">{transaction ? 'Editar lançamento' : 'Novo lançamento'}</h1>
        <BackLink to={monthPath(month)} />
      </div>
      {transaction?.ruleId && (
        <p>
          Este lançamento vem de um fixo. A mudança vale só para ele.{' '}
          <Link to={`/fixos/${transaction.ruleId}`} className="underline underline-offset-4">
            Ver o fixo
          </Link>
        </p>
      )}
      <form
        ref={formRef}
        noValidate
        onSubmit={handleSubmit}
        className="flex flex-col gap-4 rounded-lg border bg-white p-4"
      >
        {onReload && isStaleVersion(save.error) ? (
          <StaleVersionNotice message={errorMessage(save.error)} onReload={onReload} />
        ) : (
          general && <p role="alert" className="text-red-700">{general}</p>
        )}
        <TypeChoice value={kind} onChange={handleKind} />
        <FormField
          label="Descrição"
          name="description"
          autoComplete="off"
          defaultValue={loaded?.description}
          error={fieldErrors.description}
        />
        <AmountField
          label="Valor"
          name="amount"
          amount={loaded?.amount}
          error={fieldErrors.amount ?? amountError}
          onEdit={() => setAmountError(undefined)}
        />
        <DateField
          label="Vencimento"
          name="dueOn"
          date={loaded?.dueOn ?? today()}
          error={dueOnError ?? fieldErrors.dueOn}
          onEdit={() => setDueOnError(undefined)}
        />
        <CategoryChoice
          categories={categories}
          kind={kind}
          current={transaction?.category}
          value={categoryId}
          error={fieldErrors.categoryId}
          onChange={setCategoryId}
        />
        {!transaction && (
          <>
            <div className="flex items-center gap-2">
              <input
                id={checkboxId}
                type="checkbox"
                checked={paid}
                onChange={(e) => {
                  setPaid(e.target.checked)
                  setSettledOnError(undefined)
                }}
                className="size-4"
              />
              <label htmlFor={checkboxId}>{income ? 'Já foi recebido' : 'Já foi pago'}</label>
            </div>
            {paid && (
              <DateField
                label={income ? 'Data do recebimento' : 'Data do pagamento'}
                name="settledOn"
                date={today()}
                error={settledOnError ?? fieldErrors.settledOn}
                onEdit={() => setSettledOnError(undefined)}
              />
            )}
          </>
        )}
        <Button type="submit" disabled={save.isPending || !categories.isSuccess}>Salvar</Button>
      </form>
      {transaction && !transaction.ruleId && <DeleteTransaction transaction={transaction} />}
    </div>
  )
}

function EditTransaction({ id }: { id: string }) {
  const { data, error, isPending, refetch } = useTransaction(id)

  const [reloads, setReloads] = useState(0)

  // A failed reload keeps the form, and what was typed in it.
  async function reload() {
    const { isSuccess } = await refetch()
    if (isSuccess) setReloads((count) => count + 1)
  }

  // Data comes first: after a delete or a 404 on save, the refresh fails but the form stays.
  if (data) return <TransactionForm key={`${data.id}-${reloads}`} transaction={data} onReload={() => void reload()} />
  if (isPending) return <p role="status">Carregando...</p>
  if (isNotFound(error)) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">{errorMessage(error)}</p>
        <BackLink to="/lancamentos" />
      </div>
    )
  }
  return (
    <div className="flex flex-col items-start gap-4">
      <p role="alert">Não foi possível carregar o lançamento.</p>
      <Button onClick={() => void refetch()}>Tentar novamente</Button>
    </div>
  )
}

export function TransactionFormPage() {
  const { id } = useParams()
  return id ? <EditTransaction id={id} /> : <TransactionForm />
}
