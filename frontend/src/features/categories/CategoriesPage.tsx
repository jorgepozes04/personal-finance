import { useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { updateCategory, type Category } from '../../api/categories'
import { errorMessage } from '../../api/errorMessage'
import { RefreshError } from '../../components/RefreshError'
import type { Reload } from '../../components/StaleVersionNotice'
import { useReload } from '../../components/useReload'
import { useRestoreFocus } from '../../components/useRestoreFocus'
import { CreateCategoryForm, EditCategoryForm } from './CategoryForm'
import { useCategories, useCategoryMutation } from './useCategories'

const ARCHIVED_FOCUS = 'archived'
const LOAD_FAILED = 'Não foi possível carregar as categorias.'
const editFocus = (category: Category) => `edit-${category.id}`

type RowProps = {
  category: Category
  editing: boolean
  // Changes when the edit form has to be filled again.
  reloads: number
  reload: Reload
  focusAfter: (key: string) => void
  onEdit: () => void
  onCancel: () => void
}

function Swatch({ color }: { color: string }) {
  return <span aria-hidden className="size-4 shrink-0 rounded-full border" style={{ backgroundColor: color }} />
}

function Name({ children }: { children: string }) {
  return <span className="min-w-0 flex-1 break-words">{children}</span>
}

// PUT replaces everything, so the current name and color go along, with the version they came from.
function useArchive(category: Category, archived: boolean) {
  return useCategoryMutation(() =>
    updateCategory(category.id, { name: category.name, color: category.color, archived, version: category.version }),
  )
}

function ArchiveError({ error }: { error: unknown }) {
  return error ? <p role="alert" className="basis-full text-red-700">{errorMessage(error)}</p> : null
}

function ActiveRow({ category, editing, reloads, reload, focusAfter, onEdit, onCancel }: RowProps) {
  const archive = useArchive(category, true)
  const { ref, remember } = useRestoreFocus<HTMLButtonElement>(archive.isPending)

  if (editing) {
    return (
      <li className="py-3">
        <EditCategoryForm
          key={`${category.id}-${reloads}`}
          category={category}
          reload={reload}
          onSaved={() => {
            focusAfter(editFocus(category))
            onCancel()
          }}
          onCancel={() => {
            focusAfter(editFocus(category))
            onCancel()
          }}
        />
      </li>
    )
  }

  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-2 py-3">
      <Swatch color={category.color} />
      <Name>{category.name}</Name>
      <div className="flex gap-2">
        <Button
          variant="outline"
          size="sm"
          aria-label={`Editar ${category.name}`}
          data-focus={editFocus(category)}
          onClick={onEdit}
        >
          Editar
        </Button>
        <Button
          ref={ref}
          variant="outline"
          size="sm"
          disabled={archive.isPending}
          aria-label={`Arquivar ${category.name}`}
          onClick={() =>
            archive.mutate(undefined, { onSuccess: () => focusAfter(ARCHIVED_FOCUS), onError: remember })
          }
        >
          Arquivar
        </Button>
      </div>
      <ArchiveError error={archive.error} />
    </li>
  )
}

function ArchivedRow({ category, focusAfter }: Pick<RowProps, 'category' | 'focusAfter'>) {
  const restore = useArchive(category, false)
  const { ref, remember } = useRestoreFocus<HTMLButtonElement>(restore.isPending)

  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-2 py-3">
      <Swatch color={category.color} />
      <Name>{category.name}</Name>
      <span className="text-muted-foreground">{category.type === 'INCOME' ? 'Entrada' : 'Saída'}</span>
      <Button
        ref={ref}
        variant="outline"
        size="sm"
        disabled={restore.isPending}
        aria-label={`Restaurar ${category.name}`}
        onClick={() =>
          restore.mutate(undefined, { onSuccess: () => focusAfter(editFocus(category)), onError: remember })
        }
      >
        Restaurar
      </Button>
      <ArchiveError error={restore.error} />
    </li>
  )
}

export function CategoriesPage() {
  const { data: categories, isPending, isRefetchError, refetch } = useCategories()
  const [editingId, setEditingId] = useState<string>()
  const [pendingFocus, setPendingFocus] = useState<string>()
  const { reloads, notice, reset } = useReload(refetch, LOAD_FAILED)
  const page = useRef<HTMLDivElement>(null)
  const title = useRef<HTMLHeadingElement>(null)

  // The target may only exist after the list refreshes, so this runs again when it does.
  useEffect(() => {
    if (!pendingFocus) return
    const target = page.current?.querySelector<HTMLElement>(`[data-focus="${pendingFocus}"]`)
    if (!target) return
    target.focus()
    setPendingFocus(undefined)
  }, [pendingFocus, categories])

  if (isPending) return <p role="status">Carregando...</p>
  // With data, a failed refresh keeps the screen, and what was typed in it.
  if (!categories) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">{LOAD_FAILED}</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  }

  const active = categories.filter((category) => !category.archived)
  const archived = categories.filter((category) => category.archived)

  function activeSection(title: string, type: Category['type']) {
    const items = active.filter((category) => category.type === type)
    return (
      <section aria-labelledby={`categories-${type}`}>
        <h2 id={`categories-${type}`} className="text-lg font-semibold">{title}</h2>
        {items.length === 0 ? (
          <p className="py-3 text-muted-foreground">Nenhuma categoria.</p>
        ) : (
          <ul className="divide-y">
            {items.map((category) => (
              <ActiveRow
                key={category.id}
                category={category}
                editing={editingId === category.id}
                reloads={reloads}
                reload={notice}
                focusAfter={setPendingFocus}
                onEdit={() => {
                  reset()
                  setEditingId(category.id)
                }}
                onCancel={() => setEditingId(undefined)}
              />
            ))}
          </ul>
        )}
      </section>
    )
  }

  return (
    <div ref={page} className="flex flex-col gap-6">
      <h1 ref={title} tabIndex={-1} className="text-2xl font-semibold">Categorias</h1>
      <CreateCategoryForm />
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      {activeSection('Entradas', 'INCOME')}
      {activeSection('Saídas', 'EXPENSE')}
      <section aria-label="Arquivadas">
        <details>
          <summary data-focus={ARCHIVED_FOCUS} className="cursor-pointer text-lg font-semibold">
            Arquivadas ({archived.length})
          </summary>
          {archived.length === 0 ? (
            <p className="py-3 text-muted-foreground">Nenhuma categoria arquivada.</p>
          ) : (
            <ul className="divide-y">
              {archived.map((category) => (
                <ArchivedRow key={category.id} category={category} focusAfter={setPendingFocus} />
              ))}
            </ul>
          )}
        </details>
      </section>
    </div>
  )
}
