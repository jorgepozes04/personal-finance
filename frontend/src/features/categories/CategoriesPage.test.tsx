import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { Category } from '../../api/categories'
import {
  bodiesOf,
  countOf,
  deferred,
  json,
  networkFailure,
  ok,
  queryClient,
  renderLoggedIn,
  routes,
  status,
  type UserEvents,
  STALE_MESSAGE,
  staleVersion,
} from '../../test/renderApp'

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false, version: 0 }
const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false, version: 4 }
const food: Category = { id: 'c3', name: 'Mercado', type: 'EXPENSE', color: '#f97316', archived: false, version: 0 }
const gifts: Category = { id: 'c4', name: 'Presentes', type: 'EXPENSE', color: '#db2777', archived: true, version: 5 }

const LIST = 'GET /api/categories'

function serves(categories: Category[]) {
  routes[LIST] = () => Response.json(categories)
}

async function openPage(categories: Category[] = [salary, housing, food, gifts]) {
  serves(categories)
  const user = await renderLoggedIn('/categorias')
  await screen.findByRole('heading', { name: 'Categorias' })
  return user
}

const section = (name: string) => screen.getByRole('region', { name })
// The first button of a row is named after its category, as in 'Editar Moradia'.
const namesIn = (name: string) =>
  within(section(name))
    .queryAllByRole('listitem')
    .map((item) => within(item).getAllByRole('button')[0].getAttribute('aria-label')!.replace(/^\S+ /, ''))

async function openArchived(user: UserEvents) {
  await user.click(screen.getByText(/^Arquivadas/))
}

// Real browsers drop the focus from a button that becomes disabled, jsdom does not. The wait
// lets the disabled button be rendered first.
async function blurWhileDisabled() {
  await new Promise((resolve) => setTimeout(resolve, 20))
  if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
}

describe('category list', () => {
  it('is reachable from the navigation', async () => {
    serves([])
    const user = await renderLoggedIn()

    await user.click(screen.getByRole('link', { name: 'Categorias' }))

    expect(await screen.findByRole('heading', { name: 'Categorias' })).toBeInTheDocument()
  })

  it('groups active categories by type and keeps archived ones apart', async () => {
    const user = await openPage()
    await screen.findByText('Salário')

    expect(namesIn('Entradas')).toEqual(['Salário'])
    expect(namesIn('Saídas')).toEqual(['Moradia', 'Mercado'])
    expect(screen.getByRole('button', { name: 'Editar Moradia' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Arquivar Moradia' })).toBeInTheDocument()
    await openArchived(user)
    expect(within(section('Arquivadas')).getByText('Presentes')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Restaurar Presentes' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Editar Presentes' })).not.toBeInTheDocument()
  })

  it('shows progress while loading', async () => {
    routes[LIST] = () => deferred().promise
    await renderLoggedIn('/categorias')

    expect(await screen.findByText('Carregando...')).toBeInTheDocument()
  })

  it('offers to try again when loading fails', async () => {
    routes[LIST] = networkFailure
    const user = await renderLoggedIn('/categorias')

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as categorias.')

    serves([salary])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Salário')).toBeInTheDocument()
  })

  it('keeps the screen and what was typed when a background refresh fails', async () => {
    const user = await openPage()
    const form = screen.getByRole('form', { name: 'Nova categoria' })
    await user.type(within(form).getByLabelText('Nome'), 'Merc')
    routes[LIST] = status(502)

    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await waitFor(() => expect(queryClient.getQueryState(['categories'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByRole('form', { name: 'Nova categoria' })).toBe(form)
    expect(within(form).getByLabelText('Nome')).toHaveValue('Merc')
    expect(screen.queryByText('Não foi possível carregar as categorias.')).not.toBeInTheDocument()
  })

  it('warns that the list may be outdated, and trying again refreshes it without losing anything', async () => {
    const user = await openPage()
    const form = screen.getByRole('form', { name: 'Nova categoria' })
    await user.type(within(form).getByLabelText('Nome'), 'Merc')
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['categories'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível atualizar. Os dados podem estar desatualizados.',
    )
    serves([salary, { ...housing, name: 'Casa' }, food, gifts])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Casa')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Categorias' })).toHaveFocus()
    expect(within(form).getByLabelText('Nome')).toHaveValue('Merc')
  })

  it('leaves the focus where it is when the warning goes away by itself', async () => {
    const user = await openPage()
    const form = screen.getByRole('form', { name: 'Nova categoria' })
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await screen.findByRole('alert')
    await user.type(within(form).getByLabelText('Nome'), 'Merc')

    serves([salary])
    await queryClient.refetchQueries({ queryKey: ['categories'] })

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(within(form).getByLabelText('Nome')).toHaveFocus()
  })
})

describe('creating', () => {
  it('sends name, type and color, clears the name and lists the new category', async () => {
    const user = await openPage([salary])
    const created: Category = { id: 'c9', name: 'Lazer', type: 'EXPENSE', color: '#123456', archived: false, version: 0 }
    routes['POST /api/categories'] = () => {
      serves([salary, created])
      return Response.json(created, { status: 201 })
    }
    const form = screen.getByRole('form', { name: 'Nova categoria' })

    await user.type(within(form).getByLabelText('Nome'), 'Lazer')
    await user.selectOptions(within(form).getByLabelText('Tipo'), 'Saída')
    // A color input accepts a value, not typing.
    const color = within(form).getByLabelText('Cor') as HTMLInputElement
    await user.click(color)
    color.value = '#123456'
    await user.click(within(form).getByRole('button', { name: 'Criar categoria' }))

    expect(await screen.findByText('Lazer')).toBeInTheDocument()
    expect(bodiesOf('POST /api/categories')).toEqual([{ name: 'Lazer', type: 'EXPENSE', color: '#123456' }])
    expect(within(form).getByLabelText('Nome')).toHaveValue('')
  })

  it('shows a field message and focuses the field', async () => {
    const user = await openPage([])
    routes['POST /api/categories'] = json(400, { errors: { name: 'Informe um nome.' } })
    const form = screen.getByRole('form', { name: 'Nova categoria' })

    await user.click(within(form).getByRole('button', { name: 'Criar categoria' }))

    expect(await within(form).findByText('Informe um nome.')).toBeInTheDocument()
    expect(within(form).getByLabelText('Nome')).toHaveAccessibleDescription('Informe um nome.')
    expect(within(form).getByLabelText('Nome')).toHaveFocus()
  })

  it('shows a conflict as an alert and keeps what was typed', async () => {
    const user = await openPage([])
    routes['POST /api/categories'] = json(409, {
      detail: 'Já existe uma categoria com este nome. Ela pode estar arquivada.',
    })
    const form = screen.getByRole('form', { name: 'Nova categoria' })

    await user.type(within(form).getByLabelText('Nome'), 'Moradia')
    await user.click(within(form).getByRole('button', { name: 'Criar categoria' }))

    expect(await within(form).findByRole('alert')).toHaveTextContent('Já existe uma categoria com este nome.')
    expect(within(form).getByLabelText('Nome')).toHaveValue('Moradia')
  })

  it('shows an alert for a field the form does not render', async () => {
    const user = await openPage([])
    routes['POST /api/categories'] = json(400, { errors: { archived: 'Informe se está arquivada.' } })
    const form = screen.getByRole('form', { name: 'Nova categoria' })

    await user.type(within(form).getByLabelText('Nome'), 'Moradia')
    await user.click(within(form).getByRole('button', { name: 'Criar categoria' }))

    expect(await within(form).findByRole('alert')).toHaveTextContent('Informe se está arquivada.')
  })
})

describe('editing', () => {
  it('sends name, color and archived, then shows the new name', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = () => {
      serves([salary, { ...housing, name: 'Casa' }, food, gifts])
      return Response.json({ ...housing, name: 'Casa' })
    }

    await user.click(screen.getByRole('button', { name: 'Editar Moradia' }))
    const form = screen.getByRole('form', { name: 'Editar Moradia' })
    expect(within(form).getByLabelText('Nome')).toHaveFocus()
    await user.clear(within(form).getByLabelText('Nome'))
    await user.type(within(form).getByLabelText('Nome'), 'Casa')
    await user.click(within(form).getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Casa')).toBeInTheDocument()
    expect(bodiesOf('PUT /api/categories/c2')).toEqual([{ name: 'Casa', color: '#2563eb', archived: false, version: 4 }])
    await waitFor(() => expect(screen.getByRole('button', { name: 'Editar Casa' })).toHaveFocus())
  })

  it('sends the version it loaded even after a background refresh brings a newer one', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = () => Response.json(housing)

    await user.click(screen.getByRole('button', { name: 'Editar Moradia' }))
    serves([salary, { ...housing, color: '#000000', version: 9 }, food, gifts])
    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await waitFor(() =>
      expect(queryClient.getQueryData<Category[]>(['categories'])?.find((c) => c.id === 'c2')?.version).toBe(9),
    )
    const form = screen.getByRole('form', { name: 'Editar Moradia' })
    await user.click(within(form).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf('PUT /api/categories/c2')).toHaveLength(1))
    expect(bodiesOf('PUT /api/categories/c2')).toEqual([{ name: 'Moradia', color: '#2563eb', archived: false, version: 4 }])
  })

  it('restores the row on cancel and returns focus to its Editar button', async () => {
    const user = await openPage()

    await user.click(screen.getByRole('button', { name: 'Editar Moradia' }))
    await user.type(screen.getByRole('form', { name: 'Editar Moradia' }).querySelector('input')!, 'xyz')
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByRole('form', { name: 'Editar Moradia' })).not.toBeInTheDocument()
    expect(screen.getByText('Moradia')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Editar Moradia' })).toHaveFocus()
  })

  it('shows a conflict inside the edit form', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = json(409, { detail: 'Já existe uma categoria com este nome.' })

    await user.click(screen.getByRole('button', { name: 'Editar Moradia' }))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma categoria com este nome.')
    expect(screen.getByRole('form', { name: 'Editar Moradia' })).toBeInTheDocument()
  })
})

describe('archiving and restoring', () => {
  it('archives with the current name and color and moves the category', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = () => {
      serves([salary, food, { ...housing, archived: true }, gifts])
      return Response.json({ ...housing, archived: true })
    }

    await user.click(screen.getByRole('button', { name: 'Arquivar Moradia' }))

    await waitFor(() => expect(namesIn('Saídas')).toEqual(['Mercado']))
    expect(bodiesOf('PUT /api/categories/c2')).toEqual([{ name: 'Moradia', color: '#2563eb', archived: true, version: 4 }])
    await openArchived(user)
    expect(within(section('Arquivadas')).getByText('Moradia')).toBeInTheDocument()
    expect(screen.getByText(/^Arquivadas/)).toHaveFocus()
  })

  it('restores a category and moves it back', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c4'] = () => {
      serves([salary, housing, food, { ...gifts, archived: false }])
      return Response.json({ ...gifts, archived: false })
    }

    await openArchived(user)
    await user.click(screen.getByRole('button', { name: 'Restaurar Presentes' }))

    await waitFor(() => expect(namesIn('Saídas')).toEqual(['Moradia', 'Mercado', 'Presentes']))
    expect(bodiesOf('PUT /api/categories/c4')).toEqual([{ name: 'Presentes', color: '#db2777', archived: false, version: 5 }])
    expect(screen.getByRole('button', { name: 'Editar Presentes' })).toHaveFocus()
  })

  it('disables the button while the request runs and sends it once', async () => {
    const user = await openPage()
    const answer = deferred()
    routes['PUT /api/categories/c2'] = () => answer.promise

    await user.dblClick(screen.getByRole('button', { name: 'Arquivar Moradia' }))

    expect(screen.getByRole('button', { name: 'Arquivar Moradia' })).toBeDisabled()
    answer.resolve(Response.json({ ...housing, archived: true }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Arquivar Moradia' })).toBeEnabled())
    expect(countOf('PUT /api/categories/c2')).toBe(1)
  })

  it('shows a failure in an alert and keeps the category', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = status(500)

    await user.click(screen.getByRole('button', { name: 'Arquivar Moradia' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    expect(namesIn('Saídas')).toEqual(['Moradia', 'Mercado'])
  })

  it.each([
    ['Arquivar Moradia', 'PUT /api/categories/c2'],
    ['Restaurar Presentes', 'PUT /api/categories/c4'],
  ])('returns the focus to "%s" after a slow failure', async (name, request) => {
    const user = await openPage()
    routes[request] = async () => {
      await blurWhileDisabled()
      return new Response(null, { status: 500 })
    }
    await openArchived(user)

    await user.click(screen.getByRole('button', { name }))

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name })).toHaveFocus())
  })

  it('moves the focus to the archived list after a slow success, even if the refresh fails', async () => {
    const user = await openPage()
    routes['PUT /api/categories/c2'] = async () => {
      await blurWhileDisabled()
      routes[LIST] = status(502)
      return Response.json({ ...housing, archived: true })
    }

    await user.click(screen.getByRole('button', { name: 'Arquivar Moradia' }))

    await waitFor(() => expect(screen.getByRole('button', { name: 'Arquivar Moradia' })).toBeEnabled())
    expect(screen.getByText(/^Arquivadas/)).toHaveFocus()
  })
})

it('invalidates transactions and recurring rules after a category changes', async () => {
  const user = await openPage()
  queryClient.setQueryData(['transactions', '2026-12'], [])
  queryClient.setQueryData(['transaction', 't1'], {})
  queryClient.setQueryData(['recurring-rules'], [])
  queryClient.setQueryData(['recurring-rule', 'r1'], {})
  routes['PUT /api/categories/c2'] = ok({ ...housing, archived: true })

  await user.click(screen.getByRole('button', { name: 'Arquivar Moradia' }))

  await waitFor(() => {
    expect(queryClient.getQueryState(['transactions', '2026-12'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['transaction', 't1'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['recurring-rules'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['recurring-rule', 'r1'])?.isInvalidated).toBe(true)
  })
})

describe('a category that changed elsewhere', () => {
  const SAVE = 'PUT /api/categories/c2'
  const changed: Category = { ...housing, name: 'Casa', color: '#000000', version: 1 }

  async function saveStale(version: number) {
    const current = { ...housing, version }
    const user = await openPage([salary, current, food, gifts])
    routes[SAVE] = staleVersion
    await user.click(screen.getByRole('button', { name: 'Editar Moradia' }))
    serves([salary, changed, food, gifts])
    await user.type(screen.getByLabelText('Nome', { selector: 'li input' }), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    return user
  }

  const editForm = () => within(section('Saídas')).getByRole('form')

  it('does not carry a failed reload over to the next edit', async () => {
    const user = await saveStale(4)
    routes[LIST] = status(502)
    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))
    await screen.findByText('Não foi possível carregar as categorias.')

    await user.click(screen.getByRole('button', { name: 'Cancelar' }))
    await user.click(screen.getByRole('button', { name: 'Editar Casa' }))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByText(STALE_MESSAGE)

    expect(screen.queryByText('Não foi possível carregar as categorias.')).not.toBeInTheDocument()
  })

  it('keeps what was typed on a stale version', async () => {
    await saveStale(4)

    expect(screen.getByRole('alert')).toHaveTextContent(STALE_MESSAGE)
    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeEnabled()
    expect(countOf(LIST)).toBe(2)
    expect(within(editForm()).getByLabelText('Nome')).toHaveValue('Moradia novo')
    expect(within(editForm()).getByLabelText('Cor')).toHaveValue('#2563eb')
  })

  it('reloads the current version on request', async () => {
    const user = await saveStale(0)

    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    await waitFor(() => expect(within(editForm()).getByLabelText('Nome')).toHaveValue('Casa'))
    expect(within(editForm()).getByLabelText('Cor')).toHaveValue('#000000')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    expect(bodiesOf(SAVE)).toHaveLength(2)
    expect(bodiesOf(SAVE)[1]).toMatchObject({ name: 'Casa', version: 1 })
  })

  it('shows the message and refreshes when archiving with a stale version', async () => {
    const user = await openPage()
    routes[SAVE] = staleVersion
    serves([salary, changed, food, gifts])

    await user.click(screen.getByRole('button', { name: 'Arquivar Moradia' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(STALE_MESSAGE)
    expect(await screen.findByRole('button', { name: 'Arquivar Casa' })).toBeEnabled()
    expect(countOf(LIST)).toBe(2)
  })
})
