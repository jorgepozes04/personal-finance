import { useRef, useState, type SubmitEvent } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Card } from '../../api/cards'
import { ApiError, isNotFound, isStaleVersion } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import { createPurchase, deletePurchase, updatePurchase, type Purchase, type PurchaseInput } from '../../api/purchases'
import { AmountField } from '../../components/AmountField'
import { DateField } from '../../components/DateField'
import { DeleteSection } from '../../components/DeleteSection'
import { SelectField } from '../../components/SelectField'
import { FormField } from '../../components/FormField'
import { StaleVersionNotice } from '../../components/StaleVersionNotice'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { formatDate, formatMonth, INVALID_DATE, parseDate, today } from '../../lib/dates'
import { firstInvoice, installmentHint, splitInstallments } from '../../lib/invoicePreview'
import { INVALID_AMOUNT, parseAmount } from '../../lib/money'
import { CategoryChoice } from '../categories/CategoryChoice'
import { useCategories } from '../categories/useCategories'
import { useCards } from './useCards'
import { usePurchase, usePurchaseMutation } from './usePurchases'

const CHOOSE_CARD = 'Escolha um cartão.'
const TOO_SMALL = 'Cada parcela precisa ter pelo menos R$ 0,01.'
const COUNTS = Array.from({ length: 24 }, (_, index) => index + 1)

// The fields checked before sending, in the order of the form.
const CHECKED_FIELDS = ['cardId', 'amount', 'purchasedOn', 'installmentCount'] as const
type CheckedField = (typeof CHECKED_FIELDS)[number]

function BackLink({ cardId }: { cardId?: string }) {
  return (
    <Link to={cardId ? `/cartoes/${cardId}` : '/cartoes'} className="underline underline-offset-4">
      {cardId ? 'Voltar ao cartão' : 'Voltar aos cartões'}
    </Link>
  )
}

function DeletePurchase({ purchase }: { purchase: Purchase }) {
  const navigate = useNavigate()
  const remove = usePurchaseMutation(() => deletePurchase(purchase.id))
  return (
    <DeleteSection
      question="Excluir esta compra?"
      onDelete={() => remove.mutateAsync(undefined)}
      onDeleted={() => navigate(`/cartoes/${purchase.cardId}`)}
    />
  )
}

type FormProps = { cards: Card[]; purchase?: Purchase; initialCardId?: string; onReload?: () => void }

function PurchaseForm({ cards, purchase, initialCardId = '', onReload }: FormProps) {
  const navigate = useNavigate()
  const formRef = useRef<HTMLFormElement>(null)
  const categories = useCategories()
  const [cardId, setCardId] = useState(purchase?.cardId ?? initialCardId)
  const [categoryId, setCategoryId] = useState(purchase?.category.id ?? '')
  const [count, setCount] = useState(purchase?.installmentCount ?? 1)
  const [amount, setAmount] = useState<string | null>(purchase?.amount ?? null)
  const [purchasedOn, setPurchasedOn] = useState(purchase?.purchasedOn ?? today())
  const [checkErrors, setCheckErrors] = useState<Partial<Record<CheckedField, string>>>({})
  // The record as the form opened it. A background refresh changes the prop, but the fields and the version sent
  // must stay the opened ones until a reload is asked for.
  const [loaded] = useState(purchase)
  const save = usePurchaseMutation((input: PurchaseInput) =>
    purchase && loaded
      ? updatePurchase(purchase.id, { ...input, version: loaded.version })
      : createPurchase(input),
  )
  const { ref: submit, remember } = useRestoreFocus<HTMLButtonElement>(save.isPending)
  // After the one above, so that a refused field takes the focus from the button.
  useFocusFirstInvalid(formRef, save.error)

  const locked = purchase?.locked ?? false
  const fieldErrors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const categoryShown = categories.isSuccess
  const general = generalError(save.error, [
    ...CHECKED_FIELDS,
    'description',
    ...(categoryShown ? ['categoryId'] : []),
  ])
  const options = cards.filter((card) => !card.archived || card.id === purchase?.cardId)
  const card = cards.find((candidate) => candidate.id === cardId)

  const checked = (field: CheckedField) => checkErrors[field] ?? fieldErrors[field]
  const clearError = (field: CheckedField) => setCheckErrors((errors) => ({ ...errors, [field]: undefined }))

  const invoice = card && purchasedOn ? firstInvoice(card.closingDay, card.dueDay, purchasedOn) : null
  const invoiceHint = invoice
    ? `Primeira parcela na fatura de ${formatMonth(invoice.dueMonth)}, que vence ${formatDate(invoice.dueOn)}.`
    : undefined

  function readAmount() {
    const input = formRef.current?.elements.namedItem('amount') as HTMLInputElement | null
    setAmount(input ? parseAmount(input.value) : null)
    clearError('amount')
  }

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    const parsedAmount = parseAmount(String(data.get('amount')))
    const date = parseDate(String(data.get('purchasedOn')))
    const errors: Partial<Record<CheckedField, string>> = {
      cardId: cardId === '' ? CHOOSE_CARD : undefined,
      amount: parsedAmount === null ? INVALID_AMOUNT : undefined,
      purchasedOn: date === null ? INVALID_DATE : undefined,
      // A zero amount is for the API to refuse, with its own message.
      installmentCount:
        parsedAmount !== null && /[1-9]/.test(parsedAmount) && splitInstallments(parsedAmount, count) === null
          ? TOO_SMALL
          : undefined,
    }
    setCheckErrors(errors)
    const firstInvalid = CHECKED_FIELDS.find((field) => errors[field])
    if (parsedAmount === null || date === null || firstInvalid) {
      // The messages of the previous attempt would mix with these.
      save.reset()
      if (firstInvalid) form.querySelector<HTMLElement>(`[name="${firstInvalid}"]`)?.focus()
      return
    }
    save.mutate(
      {
        cardId,
        description: String(data.get('description')),
        amount: parsedAmount,
        installmentCount: count,
        purchasedOn: date,
        categoryId,
      },
      { onSuccess: () => navigate(`/cartoes/${cardId}`), onError: remember },
    )
  }

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">{purchase ? 'Editar compra' : 'Nova compra'}</h1>
        <BackLink cardId={purchase?.cardId ?? (card ? card.id : undefined)} />
      </div>
      {locked && <p role="status">Esta compra está numa fatura paga. Desfaça o pagamento para alterá-la.</p>}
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
        <fieldset disabled={locked} className="flex min-w-0 flex-col gap-4">
          <SelectField
            label="Cartão"
            name="cardId"
            value={cardId}
            error={checked('cardId')}
            onChange={(e) => {
              setCardId(e.target.value)
              clearError('cardId')
            }}
          >
            <option value="">Escolha um cartão</option>
            {options.map((option) => (
              <option key={option.id} value={option.id}>
                {option.name}
                {option.archived ? ' (arquivado)' : ''}
              </option>
            ))}
          </SelectField>
          <FormField
            label="Descrição"
            name="description"
            autoComplete="off"
            defaultValue={loaded?.description}
            error={fieldErrors.description}
          />
          <AmountField
            label="Valor total"
            name="amount"
            amount={loaded?.amount}
            error={checked('amount')}
            onEdit={readAmount}
          />
          <SelectField
            label="Parcelas"
            name="installmentCount"
            value={count}
            hint={installmentHint(amount, count) ?? undefined}
            error={checked('installmentCount')}
            onChange={(e) => {
              setCount(Number(e.target.value))
              clearError('installmentCount')
            }}
          >
            {COUNTS.map((number) => (
              <option key={number} value={number}>{number}</option>
            ))}
          </SelectField>
          <DateField
            label="Data da compra"
            name="purchasedOn"
            date={loaded?.purchasedOn ?? today()}
            max={today()}
            hint={invoiceHint}
            error={checked('purchasedOn')}
            onEdit={(date) => {
              setPurchasedOn(date)
              clearError('purchasedOn')
            }}
          />
          <CategoryChoice
            categories={categories}
            kind="EXPENSE"
            current={purchase?.category}
            value={categoryId}
            error={fieldErrors.categoryId}
            onChange={setCategoryId}
          />
          {!locked && (
            <Button ref={submit} type="submit" disabled={save.isPending || !categories.isSuccess}>
              Salvar
            </Button>
          )}
        </fieldset>
      </form>
      {purchase && !locked && <DeletePurchase purchase={purchase} />}
    </div>
  )
}

function LoadError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div className="flex flex-col items-start gap-4">
      <p role="alert">{message}</p>
      <Button onClick={onRetry}>Tentar novamente</Button>
    </div>
  )
}

function NewPurchase() {
  const [params] = useSearchParams()
  const { data: cards, isPending, refetch } = useCards()

  if (isPending) return <p role="status">Carregando...</p>
  if (!cards) return <LoadError message="Não foi possível carregar os cartões." onRetry={() => void refetch()} />
  if (cards.every((card) => card.archived)) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p>
          Não há cartão ativo.{' '}
          <Link to="/cartoes/novo" className="underline underline-offset-4">Cadastrar cartão</Link>
        </p>
        <BackLink />
      </div>
    )
  }
  const wanted = params.get('cartao')
  const initial = cards.find((card) => card.id === wanted && !card.archived)
  return <PurchaseForm cards={cards} initialCardId={initial?.id} />
}

function EditPurchase({ id }: { id: string }) {
  const purchase = usePurchase(id)
  const cards = useCards()

  const [reloads, setReloads] = useState(0)

  // A failed reload keeps the form, and what was typed in it.
  async function reload() {
    const { isSuccess } = await purchase.refetch()
    if (isSuccess) setReloads((count) => count + 1)
  }

  // Data comes first: after a delete or a 404 on save, the refresh fails but the form stays.
  if (purchase.data && cards.data) {
    return (
      <PurchaseForm
        key={`${purchase.data.id}-${reloads}`}
        cards={cards.data}
        purchase={purchase.data}
        onReload={() => void reload()}
      />
    )
  }
  if (purchase.isPending || (!purchase.error && cards.isPending)) return <p role="status">Carregando...</p>
  if (isNotFound(purchase.error)) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">{errorMessage(purchase.error)}</p>
        <BackLink />
      </div>
    )
  }
  if (purchase.error) {
    return <LoadError message="Não foi possível carregar a compra." onRetry={() => void purchase.refetch()} />
  }
  return <LoadError message="Não foi possível carregar os cartões." onRetry={() => void cards.refetch()} />
}

export function PurchaseFormPage() {
  const { id } = useParams()
  return id ? <EditPurchase id={id} /> : <NewPurchase />
}
