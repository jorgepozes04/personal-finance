import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { Transaction } from '../../api/transactions'
import {
  bodiesOf,
  countOf,
  deferred,
  json,
  networkFailure,
  queryClient,
  renderLoggedIn,
  routes,
  status,
  type UserEvents,
  STALE_MESSAGE,
  staleVersion,
} from '../../test/renderApp'

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false, version: 0 }
const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false, version: 0 }
const food: Category = { id: 'c3', name: 'Mercado', type: 'EXPENSE', color: '#f97316', archived: false, version: 0 }
const gifts: Category = { id: 'c4', name: 'Presentes', type: 'EXPENSE', color: '#db2777', archived: true, version: 0 }

const rent: Transaction = {
  id: 't1',
  description: 'Aluguel',
  amount: '1500.00',
  dueOn: '2026-12-05',
  settledOn: null,
  status: 'PENDING',
  category: housing,
  ruleId: null,
  version: 2,
}

const CATEGORIES = 'GET /api/categories'
const CREATE = 'POST /api/transactions'
const ONE = 'GET /api/transactions/t1'
const SAVE = 'PUT /api/transactions/t1'
const DELETE = 'DELETE /api/transactions/t1'

const location = () => screen.getByTestId('location').textContent

function serves(categories: Category[] = [salary, housing, food, gifts]) {
  routes[CATEGORIES] = () => Response.json(categories)
}

async function openNew(categories?: Category[]) {
  serves(categories)
  const user = await renderLoggedIn('/lancamentos/novo')
  await screen.findByRole('heading', { name: 'Novo lançamento' })
  await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled())
  return user
}

async function openEdit(transaction: Transaction = rent) {
  serves()
  routes[ONE] = () => Response.json(transaction)
  const user = await renderLoggedIn('/lancamentos/t1')
  await screen.findByRole('heading', { name: 'Editar lançamento' })
  await screen.findByLabelText('Descrição')
  return user
}

async function fill(user: UserEvents, description: string, amount: string) {
  await user.type(screen.getByLabelText('Descrição'), description)
  await user.type(screen.getByLabelText('Valor'), amount)
}

const optionsOf = (label: string) =>
  within(screen.getByLabelText(label)).getAllByRole('option').map((option) => option.textContent)

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 17, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('creating a transaction', () => {
  it('offers only the active categories of the chosen type', async () => {
    const user = await openNew()

    expect(optionsOf('Categoria')).toEqual(['Escolha uma categoria', 'Moradia', 'Mercado'])
    await user.selectOptions(screen.getByLabelText('Tipo'), 'Entrada')

    expect(optionsOf('Categoria')).toEqual(['Escolha uma categoria', 'Salário'])
  })

  it('clears a category of the other type when the type changes', async () => {
    const user = await openNew()
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')

    await user.selectOptions(screen.getByLabelText('Tipo'), 'Entrada')
    await user.selectOptions(screen.getByLabelText('Tipo'), 'Saída')

    expect(screen.getByLabelText('Categoria')).toHaveValue('')
  })

  it('sends the amount as a string, omits settledOn while pending, and opens the month of the due date', async () => {
    routes['GET /api/transactions?month=2027-01'] = () => Response.json([])
    routes[CREATE] = () => Response.json({ ...rent }, { status: 201 })
    const user = await openNew()
    await fill(user, 'Mercado do mês', '1.234,56')
    await user.clear(screen.getByLabelText('Vencimento'))
    await user.type(screen.getByLabelText('Vencimento'), '15/01/2027')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Mercado')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/lancamentos?mes=2027-01'))
    expect(bodiesOf(CREATE)).toEqual([
      { description: 'Mercado do mês', amount: '1234.56', dueOn: '2027-01-15', categoryId: 'c3' },
    ])
    expect(bodiesOf(CREATE)[0]).not.toHaveProperty('settledOn')
    expect(typeof (bodiesOf(CREATE)[0] as { amount: unknown }).amount).toBe('string')
  })

  it('defaults the due date to today', async () => {
    await openNew()

    expect(screen.getByLabelText('Vencimento')).toHaveValue('17/12/2026')
  })

  it('also sends the settlement date when it was already paid, defaulting to today', async () => {
    routes['GET /api/transactions?month=2026-12'] = () => Response.json([])
    routes[CREATE] = () => Response.json({ ...rent }, { status: 201 })
    const user = await openNew()
    await fill(user, 'Aluguel', '150000')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')

    await user.click(screen.getByRole('checkbox', { name: 'Já foi pago' }))
    expect(screen.getByLabelText('Data do pagamento')).toHaveValue('17/12/2026')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf(CREATE)).toHaveLength(1))
    expect(bodiesOf(CREATE)[0]).toEqual({
      description: 'Aluguel',
      amount: '1500.00',
      dueOn: '2026-12-17',
      categoryId: 'c2',
      settledOn: '2026-12-17',
    })
  })

  it('refuses an empty payment date without sending anything', async () => {
    const user = await openNew()
    await fill(user, 'Aluguel', '150000')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')
    await user.click(screen.getByRole('checkbox', { name: 'Já foi pago' }))
    await user.clear(screen.getByLabelText('Data do pagamento'))

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe uma data válida.')).toBeInTheDocument()
    expect(screen.getByLabelText('Data do pagamento')).toHaveAccessibleDescription('Informe uma data válida.')
    expect(screen.getByLabelText('Data do pagamento')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
    await user.type(screen.getByLabelText('Data do pagamento'), '16/12/2026')
    expect(screen.queryByText('Informe uma data válida.')).not.toBeInTheDocument()
  })

  it.each(['', '31/02/2027'])('refuses %j as the due date without sending anything', async (due) => {
    const user = await openNew()
    await fill(user, 'Aluguel', '150000')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')
    fireEvent.change(screen.getByLabelText('Vencimento'), { target: { value: due } })

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByLabelText('Vencimento')).toHaveAccessibleDescription('Informe uma data válida.')
    expect(screen.getByLabelText('Vencimento')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('focuses the amount first when the payment date is invalid too', async () => {
    const user = await openNew()
    await fill(user, 'Aluguel', 'abc')
    await user.click(screen.getByRole('checkbox', { name: 'Já foi pago' }))
    await user.clear(screen.getByLabelText('Data do pagamento'))

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe uma data válida.')).toBeInTheDocument()
    expect(screen.getByText('Informe um valor válido, como 1.234,56.')).toBeInTheDocument()
    expect(screen.getByLabelText('Valor')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('calls an income received', async () => {
    const user = await openNew()

    expect(screen.getByRole('checkbox', { name: 'Já foi pago' })).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Tipo'), 'Entrada')
    await user.click(screen.getByRole('checkbox', { name: 'Já foi recebido' }))

    expect(screen.getByLabelText('Data do recebimento')).toBeInTheDocument()
  })

  it('refuses an invalid amount without sending anything', async () => {
    const user = await openNew()
    await fill(user, 'Aluguel', '0')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe um valor válido, como 1.234,56.')).toBeInTheDocument()
    expect(screen.getByLabelText('Valor')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('shows the field errors from the API and focuses the first', async () => {
    routes[CREATE] = json(400, {
      detail: 'Dados inválidos.',
      errors: { description: 'Informe uma descrição.', categoryId: 'Escolha uma categoria.' },
    })
    const user = await openNew()
    await user.type(screen.getByLabelText('Valor'), '10')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe uma descrição.')).toBeInTheDocument()
    expect(screen.getByText('Escolha uma categoria.')).toBeInTheDocument()
    expect(screen.getByLabelText('Descrição')).toHaveFocus()
    expect(screen.getByLabelText('Descrição')).toHaveAccessibleDescription('Informe uma descrição.')
    expect(screen.queryByText('Dados inválidos.')).not.toBeInTheDocument()
  })

  it('shows an error that has no field of its own', async () => {
    routes[CREATE] = json(400, { detail: 'Não foi possível ler os dados enviados.' })
    const user = await openNew()
    await fill(user, 'Aluguel', '10')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível ler os dados enviados.')
  })

  it('disables saving while the request runs', async () => {
    const request = deferred()
    routes[CREATE] = () => request.promise
    const user = await openNew()
    await fill(user, 'Aluguel', '10')
    await user.selectOptions(screen.getByLabelText('Categoria'), 'Moradia')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()
    request.resolve(Response.json({ detail: 'x' }, { status: 400 }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled())
  })

  it('says so when the categories cannot be loaded, and tries again', async () => {
    routes[CATEGORIES] = networkFailure
    const user = await renderLoggedIn('/lancamentos/novo')

    expect(await screen.findByText('Não foi possível carregar as categorias.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Categoria')).not.toBeInTheDocument()
    serves()
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('option', { name: 'Moradia' })).toBeInTheDocument()
  })

  it('keepsTheFormUsableWhenACategoryRefreshFails', async () => {
    await openNew()
    routes[CATEGORIES] = status(502)

    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await waitFor(() => expect(queryClient.getQueryState(['categories'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByLabelText('Categoria')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled()
    expect(screen.queryByText('Não foi possível carregar as categorias.')).not.toBeInTheDocument()
  })

  it('points to the categories when there is no active one of the type', async () => {
    const user = await openNew([salary, gifts])

    expect(screen.getByText('Não há categoria de saída ativa.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Categoria')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Cadastrar categoria' })).toHaveAttribute('href', '/categorias')
    await user.selectOptions(screen.getByLabelText('Tipo'), 'Entrada')

    expect(screen.getByLabelText('Categoria')).toBeInTheDocument()
  })

  it('goes back to the list without saving', async () => {
    routes['GET /api/transactions?month=2026-12'] = () => Response.json([])
    const user = await openNew()

    await user.click(screen.getByRole('link', { name: 'Voltar aos lançamentos' }))

    expect(location()).toBe('/lancamentos?mes=2026-12')
  })
})

describe('editing a transaction', () => {
  it('loads the values, without offering to settle', async () => {
    await openEdit()

    expect(screen.getByLabelText('Tipo')).toHaveValue('EXPENSE')
    expect(screen.getByLabelText('Descrição')).toHaveValue('Aluguel')
    expect(screen.getByLabelText('Valor')).toHaveValue('1.500,00')
    expect(screen.getByLabelText('Vencimento')).toHaveValue('05/12/2026')
    expect(screen.getByLabelText('Categoria')).toHaveValue('c2')
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
  })

  it('keeps the archived category the transaction already uses, marked as archived', async () => {
    await openEdit({ ...rent, category: gifts })

    expect(optionsOf('Categoria')).toEqual(['Escolha uma categoria', 'Moradia', 'Mercado', 'Presentes (arquivada)'])
    expect(screen.getByLabelText('Categoria')).toHaveValue('c4')
  })

  it('opens with the current values after the transaction changed elsewhere', async () => {
    routes['GET /api/transactions?month=2026-12'] = () => Response.json([rent])
    routes[SAVE] = () => Response.json(rent)
    const user = await openEdit()
    await user.click(screen.getByRole('link', { name: 'Voltar aos lançamentos' }))
    const link = await screen.findByRole('link', { name: 'Aluguel' })
    routes[ONE] = () => Response.json({ ...rent, amount: '1750.00', version: 3 })

    await user.click(link)
    await user.type(await screen.findByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toEqual({
      description: 'Aluguel novo',
      amount: '1750.00',
      dueOn: '2026-12-05',
      categoryId: 'c2',
      version: 3,
    })
  })

  it('sends the version it loaded even after a background refresh brings a newer one', async () => {
    routes[SAVE] = () => Response.json(rent)
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...rent, amount: '1750.00', version: 3 })

    await queryClient.refetchQueries({ queryKey: ['transaction', 't1'] })
    await waitFor(() => expect(queryClient.getQueryData<Transaction>(['transaction', 't1'])?.version).toBe(3))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toEqual({
      description: 'Aluguel',
      amount: '1500.00',
      dueOn: '2026-12-05',
      categoryId: 'c2',
      version: 2,
    })
  })

  it('keeps what was typed when a background refresh fails', async () => {
    const user = await openEdit()
    await user.type(screen.getByLabelText('Descrição'), ' novo')
    routes[ONE] = status(502)

    await queryClient.refetchQueries({ queryKey: ['transaction'] })
    await waitFor(() => expect(queryClient.getQueryState(['transaction', 't1'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByLabelText('Descrição')).toHaveValue('Aluguel novo')
  })

  it('clears the category when the type changes before the categories load', async () => {
    const list = deferred()
    routes[CATEGORIES] = () => list.promise
    routes[ONE] = () => Response.json(rent)
    routes[SAVE] = json(400, { errors: { categoryId: 'Escolha uma categoria.' } })
    const user = await renderLoggedIn('/lancamentos/t1')

    await user.selectOptions(await screen.findByLabelText('Tipo'), 'Entrada')
    list.resolve(Response.json([salary, housing]))
    await screen.findByLabelText('Categoria')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toHaveProperty('categoryId', '')
  })

  it('saves and returns to the month of the due date', async () => {
    routes[SAVE] = () => Response.json(rent)
    routes['GET /api/transactions?month=2026-11'] = () => Response.json([])
    const user = await openEdit()
    await user.clear(screen.getByLabelText('Valor'))
    await user.type(screen.getByLabelText('Valor'), '160050')
    await user.clear(screen.getByLabelText('Vencimento'))
    await user.type(screen.getByLabelText('Vencimento'), '30/11/2026')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/lancamentos?mes=2026-11'))
    expect(bodiesOf(SAVE)).toEqual([
      { description: 'Aluguel', amount: '1600.50', dueOn: '2026-11-30', categoryId: 'c2', version: 2 },
    ])
  })

  it('shows the API message when the transaction disappeared before saving', async () => {
    routes[SAVE] = () => {
      routes[ONE] = json(404, { detail: 'Lançamento não encontrado.' })
      return Response.json({ detail: 'Lançamento não encontrado.' }, { status: 404 })
    }
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Lançamento não encontrado.')
    expect(screen.getByRole('link', { name: 'Voltar aos lançamentos' })).toBeInTheDocument()
  })

  it('asks before deleting, and cancelling deletes nothing', async () => {
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(screen.getByText('Excluir este lançamento?')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus()
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByText('Excluir este lançamento?')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir' })).toHaveFocus()
    expect(countOf(DELETE)).toBe(0)
  })

  it('deletes after confirmation and returns to the month', async () => {
    routes[DELETE] = () => new Response(null, { status: 204 })
    routes['GET /api/transactions?month=2026-12'] = () => Response.json([])
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    await waitFor(() => expect(location()).toBe('/lancamentos?mes=2026-12'))
    expect(countOf(DELETE)).toBe(1)
    expect(screen.queryByText('Lançamento não encontrado.')).not.toBeInTheDocument()
  })

  it('shows the failure to delete and keeps the focus on the confirmation', async () => {
    routes[DELETE] = async () => {
      // Real browsers drop the focus from a button that becomes disabled, jsdom does not.
      await new Promise((resolve) => setTimeout(resolve, 20))
      if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
      return Response.json({ detail: 'Não foi possível concluir. Tente novamente.' }, { status: 500 })
    }
    const user = await openEdit()
    await user.click(screen.getByRole('button', { name: 'Excluir' }))

    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Confirmar exclusão' })).toHaveFocus())
  })

  it('cannot cancel while deleting, and forgets the failure when cancelled', async () => {
    const answer = deferred()
    routes[DELETE] = () => answer.promise
    const user = await openEdit()
    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled()
    answer.resolve(new Response(null, { status: 500 }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))
    await user.click(screen.getByRole('button', { name: 'Excluir' }))

    expect(screen.getByText('Excluir este lançamento?')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each(['PENDING', 'SETTLED', 'SKIPPED'] as const)('points a %s occurrence to its rule, and does not delete it', async (situation) => {
    await openEdit({ ...rent, ruleId: 'r1', status: situation, settledOn: situation === 'SETTLED' ? '2026-12-05' : null })

    expect(screen.getByText(/Este lançamento vem de um fixo. A mudança vale só para ele./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver o fixo' })).toHaveAttribute('href', '/fixos/r1')
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('does not mention a rule on an ordinary transaction', async () => {
    await openEdit()

    expect(screen.queryByText(/vem de um fixo/)).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Ver o fixo' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir' })).toBeInTheDocument()
  })

  it('says when the transaction does not exist, with a way back', async () => {
    serves()
    routes['GET /api/transactions/t9'] = json(404, { detail: 'Lançamento não encontrado.' })
    await renderLoggedIn('/lancamentos/t9')

    expect(await screen.findByText('Lançamento não encontrado.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar aos lançamentos' })).toHaveAttribute('href', '/lancamentos')
  })

  it('offers to try again when loading fails', async () => {
    serves()
    routes[ONE] = networkFailure
    const user = await renderLoggedIn('/lancamentos/t1')

    expect(await screen.findByText('Não foi possível carregar o lançamento.')).toBeInTheDocument()
    routes[ONE] = () => Response.json(rent)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByLabelText('Descrição')).toHaveValue('Aluguel')
  })
})

describe('a record that changed elsewhere', () => {
  it('keeps what was typed on a stale version', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...rent, description: 'Aluguel da casa', amount: '1750.00', version: 1 })

    await user.type(screen.getByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(STALE_MESSAGE)
    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeEnabled()
    expect(countOf(ONE)).toBe(2)
    expect(screen.getByLabelText('Descrição')).toHaveValue('Aluguel novo')
    expect(screen.getByLabelText('Valor')).toHaveValue('1.500,00')
  })

  it('reloads the current version on request', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit({ ...rent, version: 0 })
    await user.type(screen.getByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    routes[ONE] = () => Response.json({ ...rent, description: 'Aluguel da casa', amount: '1750.00', version: 1 })

    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    await waitFor(() => expect(screen.getByLabelText('Valor')).toHaveValue('1.750,00'))
    expect(screen.getByLabelText('Descrição')).toHaveValue('Aluguel da casa')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    expect(bodiesOf(SAVE)).toHaveLength(2)
    expect(bodiesOf(SAVE)[1]).toMatchObject({ version: 1 })
  })
})

describe('a save without a response', () => {
  it('warns that it may have been saved, and marks the lists as outdated', async () => {
    routes[SAVE] = networkFailure
    const user = await openEdit()
    queryClient.setQueryData(['transactions', '2026-12'], [rent])

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível confirmar se a alteração foi salva. Confira a lista antes de tentar de novo.',
    )
    expect(queryClient.getQueryState(['transactions', '2026-12'])?.isInvalidated).toBe(true)
  })
})

describe('a reload that fails', () => {
  it('keeps the form and what was typed, says so, and lets the user try again', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit()
    await user.type(screen.getByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByText(STALE_MESSAGE)
    routes[ONE] = status(502)

    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    expect(await screen.findByText('Não foi possível carregar o lançamento.')).toHaveAttribute('role', 'alert')
    expect(screen.getByLabelText('Descrição')).toHaveValue('Aluguel novo')
    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeEnabled()
  })
})
