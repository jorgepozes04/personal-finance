import { useRef, useState, type SubmitEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Category } from '../../api/categories'
import { ApiError, isNotFound, isStaleVersion } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import {
  createRecurringRule,
  deleteRecurringRule,
  updateRecurringRule,
  type RecurringRule,
  type RecurringRuleInput,
} from '../../api/recurringRules'
import { AmountField } from '../../components/AmountField'
import { DateField } from '../../components/DateField'
import { DeleteSection } from '../../components/DeleteSection'
import { FormField } from '../../components/FormField'
import { StaleVersionNotice } from '../../components/StaleVersionNotice'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { currentMonth, firstDueDate, formatDate, INVALID_DATE, nextDateWithDay, parseDate, today } from '../../lib/dates'
import { INVALID_AMOUNT, parseAmount } from '../../lib/money'
import { CategoryChoice } from '../categories/CategoryChoice'
import { TypeChoice } from '../categories/TypeChoice'
import { categoryOptions, useCategories } from '../categories/useCategories'
import { useRecurringRule, useRecurringRuleMutation } from './useRecurringRules'

// The fields checked before sending, in the order of the form.
const CHECKED_FIELDS = ['amount', 'dayOfMonth', 'startsOn', 'endsOn'] as const
type CheckedField = (typeof CHECKED_FIELDS)[number]

const dayOf = (date: string) => Number(date.slice(8))

// Only the day of the chosen date is saved, so the hint says what it means.
function dueHint(dueDate: string, startsOn: string, creating: boolean): string {
  if (dueDate === '') return 'Escolha uma data. O dia dela se repete todo mês.'
  const day = dayOf(dueDate)
  // Past months are never created, even when the rule started earlier.
  const thisMonth = `${currentMonth()}-01`
  const from =
    creating && startsOn !== ''
      ? `, a partir de ${formatDate(firstDueDate(day, startsOn > thisMonth ? startsOn : thisMonth))}`
      : ''
  return `Repete todo dia ${day}${from}.${day > 28 ? ' Em meses mais curtos, vale o último dia.' : ''}`
}

function BackLink() {
  return (
    <Link to="/fixos" className="underline underline-offset-4">
      Voltar aos fixos
    </Link>
  )
}

function DeleteRule({ rule }: { rule: RecurringRule }) {
  const navigate = useNavigate()
  const remove = useRecurringRuleMutation(() => deleteRecurringRule(rule.id))
  return (
    <DeleteSection
      question="Excluir este fixo? Os lançamentos pendentes e pulados deste mês em diante também serão excluídos."
      onDelete={() => remove.mutateAsync(undefined)}
      onDeleted={() => navigate('/fixos')}
    />
  )
}

function RecurringRuleForm({ rule, onReload }: { rule?: RecurringRule; onReload?: () => void }) {
  const navigate = useNavigate()
  const formRef = useRef<HTMLFormElement>(null)
  const categories = useCategories()
  const [kind, setKind] = useState<Category['type']>(rule?.category.type ?? 'EXPENSE')
  const [categoryId, setCategoryId] = useState(rule?.category.id ?? '')
  const [dueDate, setDueDate] = useState(rule ? nextDateWithDay(currentMonth(), rule.dayOfMonth) : '')
  const [startsOn, setStartsOn] = useState(rule?.startsOn ?? today())
  const [checkErrors, setCheckErrors] = useState<Partial<Record<CheckedField, string>>>({})
  // The record as the form opened it. A background refresh changes the prop, but the fields and the version sent
  // must stay the opened ones until a reload is asked for.
  const [loaded] = useState(rule)
  const save = useRecurringRuleMutation((input: RecurringRuleInput) =>
    rule && loaded
      ? updateRecurringRule(rule.id, { ...input, version: loaded.version })
      : createRecurringRule(input),
  )
  const { ref: submit, remember } = useRestoreFocus<HTMLButtonElement>(save.isPending)
  // After the one above, so that a refused field takes the focus from the button.
  useFocusFirstInvalid(formRef, save.error)

  const fieldErrors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const categoryShown = categories.isSuccess && categoryOptions(categories.data, kind, rule?.category).length > 0
  const general = generalError(save.error, ['description', ...CHECKED_FIELDS, ...(categoryShown ? ['categoryId'] : [])])

  function handleKind(next: Category['type']) {
    setKind(next)
    // A category has a single type, so the chosen one never fits the new type.
    setCategoryId('')
  }

  const checked = (field: CheckedField) => ({
    name: field,
    error: checkErrors[field] ?? fieldErrors[field],
  })
  const clearError = (field: CheckedField) => setCheckErrors((errors) => ({ ...errors, [field]: undefined }))

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const input = (name: string) => form.elements.namedItem(name) as HTMLInputElement
    const amount = parseAmount(input('amount').value)
    const endsOnText = input('endsOn').value.trim()
    const endsOn = parseDate(endsOnText)
    const errors = {
      amount: amount === null ? INVALID_AMOUNT : undefined,
      dayOfMonth: dueDate === '' ? INVALID_DATE : undefined,
      startsOn: startsOn === '' ? INVALID_DATE : undefined,
      // A half-typed date does not mean "no end".
      endsOn: endsOnText !== '' && endsOn === null ? INVALID_DATE : undefined,
    }
    setCheckErrors(errors)
    const firstInvalid = CHECKED_FIELDS.find((field) => errors[field])
    if (amount === null || firstInvalid) {
      // The messages of the previous attempt would mix with these.
      save.reset()
      if (firstInvalid) input(firstInvalid).focus()
      return
    }
    save.mutate(
      {
        description: input('description').value,
        amount,
        dayOfMonth: dayOf(dueDate),
        categoryId,
        startsOn,
        ...(endsOn !== null && { endsOn }),
      },
      { onSuccess: () => navigate('/fixos'), onError: remember },
    )
  }

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">{rule ? 'Editar fixo' : 'Novo fixo'}</h1>
        <BackLink />
      </div>
      {rule && <p>A mudança vale para os lançamentos pendentes deste mês em diante, menos os que você ajustou.</p>}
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
          amount={loaded?.amount}
          onEdit={() => clearError('amount')}
          {...checked('amount')}
        />
        <DateField
          label="Vencimento"
          hint={dueHint(dueDate, startsOn, !rule)}
          date={dueDate}
          onEdit={(date) => {
            setDueDate(date)
            clearError('dayOfMonth')
          }}
          {...checked('dayOfMonth')}
        />
        <CategoryChoice
          categories={categories}
          kind={kind}
          current={rule?.category}
          value={categoryId}
          error={fieldErrors.categoryId}
          onChange={setCategoryId}
        />
        <DateField
          label="Início"
          date={startsOn}
          onEdit={(date) => {
            setStartsOn(date)
            clearError('startsOn')
          }}
          {...checked('startsOn')}
        />
        <DateField
          label="Fim (opcional)"
          date={loaded?.endsOn ?? undefined}
          onEdit={() => clearError('endsOn')}
          {...checked('endsOn')}
        />
        <Button ref={submit} type="submit" disabled={save.isPending || !categories.isSuccess}>Salvar</Button>
      </form>
      {rule && <DeleteRule rule={rule} />}
    </div>
  )
}

function EditRecurringRule({ id }: { id: string }) {
  const { data, error, isPending, refetch } = useRecurringRule(id)

  const [reloads, setReloads] = useState(0)

  // A failed reload keeps the form, and what was typed in it.
  async function reload() {
    const { isSuccess } = await refetch()
    if (isSuccess) setReloads((count) => count + 1)
  }

  // Data comes first: after a delete or a 404 on save, the refresh fails but the form stays.
  if (data) return <RecurringRuleForm key={`${data.id}-${reloads}`} rule={data} onReload={() => void reload()} />
  if (isPending) return <p role="status">Carregando...</p>
  if (isNotFound(error)) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">{errorMessage(error)}</p>
        <BackLink />
      </div>
    )
  }
  return (
    <div className="flex flex-col items-start gap-4">
      <p role="alert">Não foi possível carregar o lançamento fixo.</p>
      <Button onClick={() => void refetch()}>Tentar novamente</Button>
    </div>
  )
}

export function RecurringRuleFormPage() {
  const { id } = useParams()
  return id ? <EditRecurringRule id={id} /> : <RecurringRuleForm />
}
