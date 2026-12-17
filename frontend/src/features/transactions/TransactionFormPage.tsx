import { useEffect, useId, useRef, useState, type SubmitEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Category } from '../../api/categories'
import { ApiError } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import {
  createTransaction,
  deleteTransaction,
  updateTransaction,
  type CreateTransactionInput,
  type Transaction,
} from '../../api/transactions'
import { FormField } from '../../components/FormField'
import { SelectField } from '../../components/SelectField'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { currentMonth, today } from '../../lib/dates'
import { parseAmount, toAmountInput } from '../../lib/money'
import { useCategories } from '../categories/useCategories'
import { monthPath } from './paths'
import { isNotFound, useTransaction, useTransactionMutation } from './useTransactions'

type Kind = Category['type']

const INVALID_AMOUNT = 'Informe um valor válido, como 1.234,56.'
const INVALID_DATE = 'Informe uma data válida.'

function BackLink({ to }: { to: string }) {
  return (
    <Link to={to} className="underline underline-offset-4">
      Voltar aos lançamentos
    </Link>
  )
}

// Active categories of the type, plus the one the transaction already uses even if archived.
function categoryOptions(categories: Category[], kind: Kind, current?: Category) {
  return categories.filter(
    (category) => category.type === kind && (!category.archived || category.id === current?.id),
  )
}

type ChoiceProps = {
  categories: ReturnType<typeof useCategories>
  kind: Kind
  current?: Category
  value: string
  error?: string
  onChange: (id: string) => void
}

function CategoryChoice({ categories, kind, current, value, error, onChange }: ChoiceProps) {
  if (categories.isPending) return <p role="status">Carregando categorias...</p>
  if (categories.isError) {
    return (
      <div className="flex flex-col items-start gap-2">
        <p role="alert">Não foi possível carregar as categorias.</p>
        <Button type="button" variant="outline" onClick={() => void categories.refetch()}>
          Tentar novamente
        </Button>
      </div>
    )
  }
  const options = categoryOptions(categories.data, kind, current)
  if (options.length === 0) {
    return (
      <p>
        Não há categoria de {kind === 'INCOME' ? 'entrada' : 'saída'} ativa.{' '}
        <Link to="/categorias" className="underline underline-offset-4">Cadastrar categoria</Link>
      </p>
    )
  }
  return (
    <SelectField label="Categoria" name="categoryId" value={value} error={error} onChange={(e) => onChange(e.target.value)}>
      <option value="">Escolha uma categoria</option>
      {options.map((category) => (
        <option key={category.id} value={category.id}>
          {category.name}
          {category.archived ? ' (arquivada)' : ''}
        </option>
      ))}
    </SelectField>
  )
}

function DeleteSection({ transaction }: { transaction: Transaction }) {
  const navigate = useNavigate()
  const [confirming, setConfirming] = useState(false)
  const remove = useTransactionMutation(() => deleteTransaction(transaction.id))
  const open = useRef<HTMLButtonElement>(null)
  const cancel = useRef<HTMLButtonElement>(null)
  const { ref: confirm, remember } = useRestoreFocus<HTMLButtonElement>(remove.isPending)

  useEffect(() => {
    if (confirming) cancel.current?.focus()
  }, [confirming])

  function handleCancel() {
    remove.reset()
    setConfirming(false)
    open.current?.focus()
  }

  return (
    <section aria-label="Excluir" className="flex flex-col items-start gap-3 border-t pt-4">
      <Button ref={open} type="button" variant="destructive" onClick={() => setConfirming(true)}>
        Excluir
      </Button>
      {confirming && (
        <div className="flex flex-col gap-3 rounded-lg border p-4">
          <p>Excluir este lançamento?</p>
          {remove.isError && <p role="alert" className="text-red-700">{errorMessage(remove.error)}</p>}
          <div className="flex flex-wrap gap-2">
            <Button
              ref={confirm}
              type="button"
              variant="destructive"
              disabled={remove.isPending}
              onClick={() => {
                remember()
                remove.mutate(undefined, {
                  onSuccess: () => navigate(monthPath(transaction.dueOn.slice(0, 7))),
                })
              }}
            >
              Confirmar exclusão
            </Button>
            <Button ref={cancel} type="button" variant="outline" disabled={remove.isPending} onClick={handleCancel}>
              Cancelar
            </Button>
          </div>
        </div>
      )}
    </section>
  )
}

function TransactionForm({ transaction }: { transaction?: Transaction }) {
  const navigate = useNavigate()
  const formRef = useRef<HTMLFormElement>(null)
  const checkboxId = useId()
  const categories = useCategories()
  const [kind, setKind] = useState<Kind>(transaction?.category.type ?? 'EXPENSE')
  const [categoryId, setCategoryId] = useState(transaction?.category.id ?? '')
  const [paid, setPaid] = useState(false)
  const [amountError, setAmountError] = useState<string>()
  const [settledOnError, setSettledOnError] = useState<string>()
  const save = useTransactionMutation((input: CreateTransactionInput) =>
    transaction
      ? updateTransaction(transaction.id, {
          description: input.description,
          amount: input.amount,
          dueOn: input.dueOn,
          categoryId: input.categoryId,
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
    const settledOn = String(data.get('settledOn') ?? '')
    // The browser gives an empty value for a half-typed date as well.
    const settledOnMissing = paid && settledOn === ''
    setAmountError(amount === null ? INVALID_AMOUNT : undefined)
    setSettledOnError(settledOnMissing ? INVALID_DATE : undefined)
    if (amount === null || settledOnMissing) {
      const first = amount === null ? 'amount' : 'settledOn'
      event.currentTarget.querySelector<HTMLElement>(`[name="${first}"]`)?.focus()
      return
    }
    const dueOn = String(data.get('dueOn'))
    const input: CreateTransactionInput = {
      description: String(data.get('description')),
      amount,
      dueOn,
      categoryId,
    }
    // A pending transaction has no settlement date at all; null would not mean the same.
    if (paid) input.settledOn = settledOn
    save.mutate(input, { onSuccess: () => navigate(monthPath(dueOn.slice(0, 7))) })
  }

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">{transaction ? 'Editar lançamento' : 'Novo lançamento'}</h1>
        <BackLink to={monthPath(month)} />
      </div>
      <form
        ref={formRef}
        noValidate
        onSubmit={handleSubmit}
        className="flex flex-col gap-4 rounded-lg border bg-white p-4"
      >
        {general && <p role="alert" className="text-red-700">{general}</p>}
        <SelectField label="Tipo" name="kind" value={kind} onChange={(e) => handleKind(e.target.value as Kind)}>
          <option value="EXPENSE">Saída</option>
          <option value="INCOME">Entrada</option>
        </SelectField>
        <FormField
          label="Descrição"
          name="description"
          autoComplete="off"
          defaultValue={transaction?.description}
          error={fieldErrors.description}
        />
        <FormField
          label="Valor"
          name="amount"
          inputMode="decimal"
          autoComplete="off"
          hint="Por exemplo, 1.234,56"
          defaultValue={transaction ? toAmountInput(transaction.amount) : undefined}
          error={fieldErrors.amount ?? amountError}
          onChange={() => setAmountError(undefined)}
        />
        <FormField
          label="Vencimento"
          name="dueOn"
          type="date"
          defaultValue={transaction?.dueOn ?? today()}
          error={fieldErrors.dueOn}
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
              <FormField
                label={income ? 'Data do recebimento' : 'Data do pagamento'}
                name="settledOn"
                type="date"
                defaultValue={today()}
                error={settledOnError ?? fieldErrors.settledOn}
                onChange={() => setSettledOnError(undefined)}
              />
            )}
          </>
        )}
        <Button type="submit" disabled={save.isPending || !categories.isSuccess}>Salvar</Button>
      </form>
      {transaction && <DeleteSection transaction={transaction} />}
    </div>
  )
}

function EditTransaction({ id }: { id: string }) {
  const { data, error, isPending, refetch } = useTransaction(id)

  // Data comes first: after a delete or a 404 on save, the refresh fails but the form stays.
  if (data) return <TransactionForm key={data.id} transaction={data} />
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
