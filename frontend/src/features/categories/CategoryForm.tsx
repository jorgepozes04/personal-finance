import { useEffect, useRef, useState, type SubmitEvent } from 'react'
import { Button } from '@/components/ui/button'
import { createCategory, updateCategory, type Category } from '../../api/categories'
import { ApiError, isStaleVersion } from '../../api/client'
import { errorMessage, generalError } from '../../api/errorMessage'
import { FormField } from '../../components/FormField'
import { SelectField } from '../../components/SelectField'
import { StaleVersionNotice } from '../../components/StaleVersionNotice'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { useCategoryMutation } from './useCategories'

const DEFAULT_COLOR = '#2563eb'

function fieldErrorsOf(error: unknown) {
  return error instanceof ApiError ? error.fieldErrors : {}
}

function GeneralError({ error, fields }: { error: unknown; fields: string[] }) {
  const message = generalError(error, fields)
  return message ? <p role="alert" className="text-red-700">{message}</p> : null
}

export function CreateCategoryForm() {
  const formRef = useRef<HTMLFormElement>(null)
  const creation = useCategoryMutation(createCategory)
  const fieldErrors = fieldErrorsOf(creation.error)
  useFocusFirstInvalid(formRef, creation.error)

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    creation.mutate(
      {
        name: String(data.get('name')),
        type: data.get('type') === 'INCOME' ? 'INCOME' : 'EXPENSE',
        color: String(data.get('color')),
      },
      { onSuccess: () => (form.elements.namedItem('name') as HTMLInputElement).value = '' },
    )
  }

  return (
    <form
      ref={formRef}
      noValidate
      aria-label="Nova categoria"
      onSubmit={handleSubmit}
      className="flex flex-col gap-4 rounded-lg border bg-white p-4"
    >
      <h2 className="text-lg font-semibold">Nova categoria</h2>
      <GeneralError error={creation.error} fields={['name', 'type', 'color']} />
      <FormField label="Nome" name="name" autoComplete="off" error={fieldErrors.name} />
      <SelectField label="Tipo" name="type" defaultValue="EXPENSE" error={fieldErrors.type}>
        <option value="INCOME">Entrada</option>
        <option value="EXPENSE">Saída</option>
      </SelectField>
      <FormField label="Cor" name="color" type="color" defaultValue={DEFAULT_COLOR} error={fieldErrors.color} />
      <Button type="submit" disabled={creation.isPending}>Criar categoria</Button>
    </form>
  )
}

type EditProps = { category: Category; onSaved: () => void; onCancel: () => void; onReload: () => void }

export function EditCategoryForm({ category, onSaved, onCancel, onReload }: EditProps) {
  const formRef = useRef<HTMLFormElement>(null)
  // The category as the form opened it. A background refresh changes the prop, but the fields and the version sent
  // must stay the opened ones until a reload is asked for.
  const [loaded] = useState(category)
  const update = useCategoryMutation((input: { name: string; color: string }) =>
    updateCategory(category.id, { ...input, archived: loaded.archived, version: loaded.version }),
  )
  const fieldErrors = fieldErrorsOf(update.error)
  useFocusFirstInvalid(formRef, update.error)

  useEffect(() => {
    formRef.current?.querySelector('input')?.focus()
  }, [])

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    update.mutate(
      { name: String(data.get('name')), color: String(data.get('color')) },
      { onSuccess: onSaved },
    )
  }

  return (
    <form
      ref={formRef}
      noValidate
      aria-label={`Editar ${loaded.name}`}
      onSubmit={handleSubmit}
      className="flex min-w-0 flex-col gap-4"
    >
      {isStaleVersion(update.error) ? (
        <StaleVersionNotice message={errorMessage(update.error)} onReload={onReload} />
      ) : (
        <GeneralError error={update.error} fields={['name', 'color']} />
      )}
      <FormField label="Nome" name="name" autoComplete="off" defaultValue={loaded.name} error={fieldErrors.name} />
      <FormField label="Cor" name="color" type="color" defaultValue={loaded.color} error={fieldErrors.color} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={update.isPending}>Salvar</Button>
        <Button type="button" variant="outline" onClick={onCancel}>Cancelar</Button>
      </div>
    </form>
  )
}
