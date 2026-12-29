import { useRef, useState, type SubmitEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { createCard, deleteCard, updateCard, type Card, type CreateCardInput } from '../../api/cards'
import { ApiError, isNotFound, isStaleVersion } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import { AmountField } from '../../components/AmountField'
import { DeleteSection } from '../../components/DeleteSection'
import { FormField } from '../../components/FormField'
import { StaleVersionNotice } from '../../components/StaleVersionNotice'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { INVALID_AMOUNT, parseAmount } from '../../lib/money'
import { useCard, useCardMutation } from './useCards'

const INVALID_DAY = 'Informe um dia de 1 a 31.'

// The fields checked before sending, in the order of the form.
const CHECKED_FIELDS = ['limit', 'closingDay', 'dueDay'] as const
type CheckedField = (typeof CHECKED_FIELDS)[number]

function parseDay(text: string): number | null {
  const clean = text.trim()
  if (!/^\d{1,2}$/.test(clean)) return null
  const day = Number(clean)
  return day >= 1 && day <= 31 ? day : null
}

function BackLink() {
  return (
    <Link to="/cartoes" className="underline underline-offset-4">
      Voltar aos cartões
    </Link>
  )
}

function DeleteCard({ card }: { card: Card }) {
  const navigate = useNavigate()
  const remove = useCardMutation(() => deleteCard(card.id))
  return (
    <DeleteSection
      question="Excluir este cartão?"
      onDelete={() => remove.mutateAsync(undefined)}
      onDeleted={() => navigate('/cartoes')}
    />
  )
}

function CardForm({ card, onReload }: { card?: Card; onReload?: () => void }) {
  const navigate = useNavigate()
  const formRef = useRef<HTMLFormElement>(null)
  const [checkErrors, setCheckErrors] = useState<Partial<Record<CheckedField, string>>>({})
  // The record as the form opened it. A background refresh changes the prop, but the fields and the version sent
  // must stay the opened ones until a reload is asked for.
  const [loaded] = useState(card)
  const save = useCardMutation((input: CreateCardInput & { archived?: boolean }) =>
    card && loaded
      ? updateCard(card.id, { ...input, archived: input.archived ?? loaded.archived, version: loaded.version })
      : createCard(input),
  )
  const { ref: submit, remember } = useRestoreFocus<HTMLButtonElement>(save.isPending)
  // After the one above, so that a refused field takes the focus from the button.
  useFocusFirstInvalid(formRef, save.error)

  const fieldErrors = save.error instanceof ApiError ? save.error.fieldErrors : {}
  const general = generalError(save.error, ['name', ...CHECKED_FIELDS, 'archived'])

  const checked = (field: CheckedField) => ({
    name: field,
    error: checkErrors[field] ?? fieldErrors[field],
  })
  const clearError = (field: CheckedField) => setCheckErrors((errors) => ({ ...errors, [field]: undefined }))

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const input = (name: string) => form.elements.namedItem(name) as HTMLInputElement
    const limit = parseAmount(input('limit').value)
    const closingDay = parseDay(input('closingDay').value)
    const dueDay = parseDay(input('dueDay').value)
    const errors = {
      limit: limit === null ? INVALID_AMOUNT : undefined,
      closingDay: closingDay === null ? INVALID_DAY : undefined,
      dueDay: dueDay === null ? INVALID_DAY : undefined,
    }
    setCheckErrors(errors)
    const firstInvalid = CHECKED_FIELDS.find((field) => errors[field])
    if (limit === null || closingDay === null || dueDay === null || firstInvalid) {
      // The messages of the previous attempt would mix with these.
      save.reset()
      if (firstInvalid) input(firstInvalid).focus()
      return
    }
    save.mutate(
      {
        name: input('name').value,
        limit,
        closingDay,
        dueDay,
        ...(card && { archived: input('archived').checked }),
      },
      { onSuccess: () => navigate('/cartoes'), onError: remember },
    )
  }

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-2xl font-semibold">{card ? 'Editar cartão' : 'Novo cartão'}</h1>
        <BackLink />
      </div>
      {card && <p>Mudar os dias vale para as próximas faturas.</p>}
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
        <FormField
          label="Nome"
          name="name"
          autoComplete="off"
          defaultValue={loaded?.name}
          error={fieldErrors.name}
        />
        <AmountField label="Limite" amount={loaded?.limit} onEdit={() => clearError('limit')} {...checked('limit')} />
        <FormField
          label="Dia do fechamento"
          inputMode="numeric"
          autoComplete="off"
          hint="Compras a partir deste dia vão para a fatura seguinte."
          defaultValue={loaded?.closingDay}
          onChange={() => clearError('closingDay')}
          {...checked('closingDay')}
        />
        <FormField
          label="Dia do vencimento"
          inputMode="numeric"
          autoComplete="off"
          hint="Em meses mais curtos, vale o último dia."
          defaultValue={loaded?.dueDay}
          onChange={() => clearError('dueDay')}
          {...checked('dueDay')}
        />
        {card && (
          <label className="flex items-center gap-2">
            <input type="checkbox" name="archived" defaultChecked={loaded?.archived} className="size-4" />
            Arquivado
          </label>
        )}
        <Button ref={submit} type="submit" disabled={save.isPending}>Salvar</Button>
      </form>
      {card && <DeleteCard card={card} />}
    </div>
  )
}

function EditCard({ id }: { id: string }) {
  const { data, error, isPending, refetch } = useCard(id)

  const [reloads, setReloads] = useState(0)

  // A failed reload keeps the form, and what was typed in it.
  async function reload() {
    const { isSuccess } = await refetch()
    if (isSuccess) setReloads((count) => count + 1)
  }

  // Data comes first: after a delete or a 404 on save, the refresh fails but the form stays.
  if (data) return <CardForm key={`${data.id}-${reloads}`} card={data} onReload={() => void reload()} />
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
      <p role="alert">Não foi possível carregar o cartão.</p>
      <Button onClick={() => void refetch()}>Tentar novamente</Button>
    </div>
  )
}

export function CardFormPage() {
  const { id } = useParams()
  return id ? <EditCard id={id} /> : <CardForm />
}
