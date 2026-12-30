import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { RecurringRule } from '../../api/recurringRules'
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
const gifts: Category = { id: 'c4', name: 'Presentes', type: 'EXPENSE', color: '#db2777', archived: true, version: 0 }

const rent: RecurringRule = {
  id: 'r1',
  description: 'Aluguel',
  amount: '1500.00',
  dayOfMonth: 5,
  startsOn: '2026-01-10',
  endsOn: '2027-06-30',
  category: housing,
  version: 2,
}

const CATEGORIES = 'GET /api/categories'
const LIST = 'GET /api/recurring-rules'
const CREATE = 'POST /api/recurring-rules'
const ONE = 'GET /api/recurring-rules/r1'
const SAVE = 'PUT /api/recurring-rules/r1'
const DELETE = 'DELETE /api/recurring-rules/r1'

const INVALID_AMOUNT = 'Informe um valor válido, como 1.234,56.'
const INVALID_DATE = 'Informe uma data válida.'
const NOT_FOUND = 'Lançamento fixo não encontrado.'
const QUESTION =
  'Excluir este fixo? Os lançamentos pendentes e pulados deste mês em diante também serão excluídos.'

const location = () => screen.getByTestId('location').textContent
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label)
const save = (user: UserEvents) => user.click(screen.getByRole('button', { name: 'Salvar' }))

async function openNew() {
  const user = await renderLoggedIn('/fixos/novo')
  await screen.findByRole('heading', { name: 'Novo fixo' })
  await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled())
  return user
}

async function openEdit(rule: RecurringRule = rent) {
  routes[ONE] = () => Response.json(rule)
  const user = await renderLoggedIn('/fixos/r1')
  await screen.findByRole('heading', { name: 'Editar fixo' })
  await screen.findByLabelText('Categoria')
  return user
}

async function fill(user: UserEvents, { amount = '150000', due = '05/12/2026' } = {}) {
  await user.type(field('Descrição'), 'Aluguel')
  await user.type(field('Valor'), amount)
  await user.type(field('Vencimento'), due)
  await user.selectOptions(field('Categoria'), 'Moradia')
}

const halfType = (input: HTMLInputElement) => fireEvent.change(input, { target: { value: '10/01/20' } })

// Real browsers drop the focus from a button that becomes disabled, jsdom does not. The wait
// lets the disabled button be rendered first.
async function blurWhileDisabled() {
  await new Promise((resolve) => setTimeout(resolve, 20))
  if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 21, 12))
  routes[CATEGORIES] = () => Response.json([salary, housing, gifts])
  routes[LIST] = () => Response.json([])
})

afterEach(() => {
  vi.useRealTimers()
})

describe('creating a recurring rule', () => {
  it('starts today, without an end, and asks for a due date', async () => {
    await openNew()

    expect(field('Tipo')).toHaveValue('EXPENSE')
    expect(field('Início')).toHaveValue('21/12/2026')
    expect(field('Fim (opcional)')).toHaveValue('')
    expect(field('Vencimento')).toHaveAttribute('placeholder', 'dd/mm/aaaa')
    expect(field('Vencimento')).toHaveValue('')
    expect(field('Vencimento')).toHaveAccessibleDescription('Escolha uma data. O dia dela se repete todo mês.')
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('sends the amount as a string and the day as a number, omits an empty end, and returns to the list', async () => {
    routes[CREATE] = () => Response.json(rent, { status: 201 })
    const user = await openNew()
    await fill(user)

    await save(user)

    await waitFor(() => expect(location()).toBe('/fixos'))
    expect(bodiesOf(CREATE)).toEqual([
      { description: 'Aluguel', amount: '1500.00', dayOfMonth: 5, categoryId: 'c2', startsOn: '2026-12-21' },
    ])
    expect(bodiesOf(CREATE)[0]).not.toHaveProperty('endsOn')
  })

  it('sends the end when it is filled', async () => {
    routes[CREATE] = () => Response.json(rent, { status: 201 })
    const user = await openNew()
    await fill(user, { due: '31/12/2026' })
    await user.type(field('Fim (opcional)'), '30/06/2027')

    await save(user)

    await waitFor(() => expect(bodiesOf(CREATE)).toHaveLength(1))
    expect(bodiesOf(CREATE)[0]).toMatchObject({ dayOfMonth: 31, endsOn: '2027-06-30' })
  })

  it('offers only the active categories of the type, and clears the chosen one when it changes', async () => {
    const user = await openNew()
    await user.selectOptions(field('Categoria'), 'Moradia')

    await user.selectOptions(field('Tipo'), 'Entrada')

    const options = within(field('Categoria')).getAllByRole('option')
    expect(options.map((option) => option.textContent)).toEqual(['Escolha uma categoria', 'Salário'])
    expect(field('Categoria')).toHaveValue('')
  })

  it('refuses an invalid amount without sending anything', async () => {
    const user = await openNew()
    await fill(user, { amount: '0' })

    await save(user)

    expect(field('Valor')).toHaveAccessibleDescription(`Digite só os números: 123456 vira 1.234,56. ${INVALID_AMOUNT}`)
    expect(field('Valor')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
    await user.type(field('Valor'), '1')
    expect(screen.queryByText(INVALID_AMOUNT)).not.toBeInTheDocument()
  })

  it('refuses an empty or half-typed due date without sending anything', async () => {
    const user = await openNew()
    await fill(user)
    halfType(field('Vencimento'))

    await save(user)

    expect(field('Vencimento')).toHaveAccessibleDescription(new RegExp(`${INVALID_DATE}$`))
    expect(field('Vencimento')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('says which day repeats and from when, following the due date and the start', async () => {
    await openNew()
    const choose = (label: string, value: string) => fireEvent.change(field(label), { target: { value } })

    choose('Vencimento', '10/12/2026')
    expect(field('Vencimento')).toHaveAccessibleDescription('Repete todo dia 10, a partir de 10/01/2027.')
    choose('Início', '01/02/2027')
    expect(field('Vencimento')).toHaveAccessibleDescription('Repete todo dia 10, a partir de 10/02/2027.')
    choose('Vencimento', '31/12/2026')
    expect(field('Vencimento')).toHaveAccessibleDescription(
      'Repete todo dia 31, a partir de 28/02/2027. Em meses mais curtos, vale o último dia.',
    )
    // Past months are never created, even when the rule started earlier.
    choose('Início', '01/01/2026')
    expect(field('Vencimento')).toHaveAccessibleDescription(/a partir de 31\/12\/2026\./)
  })

  it('refuses a half-typed end instead of saving a rule without an end', async () => {
    const user = await openNew()
    await fill(user)
    halfType(field('Fim (opcional)'))

    await save(user)

    expect(field('Fim (opcional)')).toHaveAccessibleDescription(INVALID_DATE)
    expect(field('Fim (opcional)')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('refuses an empty start without sending anything', async () => {
    const user = await openNew()
    await fill(user)
    await user.clear(field('Início'))

    await save(user)

    expect(field('Início')).toHaveAccessibleDescription(INVALID_DATE)
    expect(field('Início')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('shows every invalid field at once and focuses the first', async () => {
    const user = await openNew()
    await user.clear(field('Início'))
    halfType(field('Fim (opcional)'))

    await save(user)

    expect(screen.getByText(INVALID_AMOUNT)).toBeInTheDocument()
    expect(screen.getAllByText(INVALID_DATE)).toHaveLength(3)
    expect(field('Valor')).toHaveFocus()
  })

  it('shows the field errors from the API and focuses the first', async () => {
    routes[CREATE] = async () => {
      await blurWhileDisabled()
      return Response.json(
        {
          detail: 'Dados inválidos.',
          errors: {
            dayOfMonth: 'Dia recusado.',
            categoryId: 'Escolha uma categoria.',
            startsOn: 'Início recusado.',
            endsOn: 'O fim não pode ser antes do início.',
          },
        },
        { status: 400 },
      )
    }
    const user = await openNew()
    await fill(user)

    await save(user)

    await waitFor(() => expect(field('Vencimento')).toHaveFocus())
    expect(field('Vencimento')).toHaveAccessibleDescription(/Dia recusado\.$/)
    expect(field('Categoria')).toHaveAccessibleDescription('Escolha uma categoria.')
    expect(field('Início')).toHaveAccessibleDescription('Início recusado.')
    expect(field('Fim (opcional)')).toHaveAccessibleDescription('O fim não pode ser antes do início.')
    expect(screen.queryByText('Dados inválidos.')).not.toBeInTheDocument()
  })

  it('replaces the errors of the API with its own when the next attempt is not sent', async () => {
    routes[CREATE] = json(400, { errors: { description: 'Informe uma descrição.' } })
    const user = await openNew()
    await fill(user)
    await save(user)
    await screen.findByText('Informe uma descrição.')

    await user.clear(field('Valor'))
    await save(user)

    expect(field('Valor')).toHaveFocus()
    expect(screen.queryByText('Informe uma descrição.')).not.toBeInTheDocument()
    expect(countOf(CREATE)).toBe(1)
  })

  it('shows a failure and gives the focus back to the button', async () => {
    routes[CREATE] = async () => {
      await blurWhileDisabled()
      return new Response(null, { status: 502 })
    }
    const user = await openNew()
    await fill(user)

    await save(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toHaveFocus())
    expect(field('Descrição')).toHaveValue('Aluguel')
  })

  it('disables saving while the request runs', async () => {
    const request = deferred()
    routes[CREATE] = () => request.promise
    const user = await openNew()
    await fill(user)

    await save(user)

    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()
    request.resolve(Response.json(rent, { status: 201 }))
    await waitFor(() => expect(location()).toBe('/fixos'))
  })
})

describe('editing a recurring rule', () => {
  it('keepsTheFormUsableWhenACategoryRefreshFails', async () => {
    await openEdit()
    routes[CATEGORIES] = status(502)

    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await waitFor(() => expect(queryClient.getQueryState(['categories'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByLabelText('Categoria')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled()
    expect(screen.queryByText('Não foi possível carregar as categorias.')).not.toBeInTheDocument()
  })

  it('loads the values and says what the change reaches', async () => {
    await openEdit()

    expect(field('Tipo')).toHaveValue('EXPENSE')
    expect(field('Descrição')).toHaveValue('Aluguel')
    expect(field('Valor')).toHaveValue('1.500,00')
    expect(field('Vencimento')).toHaveValue('05/12/2026')
    expect(field('Vencimento')).toHaveAccessibleDescription('Repete todo dia 5.')
    expect(field('Categoria')).toHaveValue('c2')
    expect(field('Início')).toHaveValue('10/01/2026')
    expect(field('Fim (opcional)')).toHaveValue('30/06/2027')
    expect(
      screen.getByText(
        'A mudança vale para os lançamentos pendentes deste mês em diante, menos os que você ajustou.',
      ),
    ).toBeInTheDocument()
  })

  it('keeps the day 31 when saved in a short month without touching the due date', async () => {
    vi.setSystemTime(new Date(2027, 1, 10, 12))
    routes[SAVE] = () => Response.json(rent)
    const user = await openEdit({ ...rent, dayOfMonth: 31 })
    expect(field('Vencimento')).toHaveValue('31/03/2027')

    await save(user)

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toMatchObject({ dayOfMonth: 31 })
  })

  it('keeps the archived category the rule already uses', async () => {
    await openEdit({ ...rent, category: gifts })

    expect(field('Categoria')).toHaveValue('c4')
    expect(screen.getByRole('option', { name: 'Presentes (arquivada)' })).toBeInTheDocument()
  })

  it('removes the end when it is cleared, and returns to the list', async () => {
    routes[SAVE] = () => Response.json({ ...rent, endsOn: null })
    const user = await openEdit()
    await user.clear(field('Fim (opcional)'))
    fireEvent.change(field('Vencimento'), { target: { value: '10/03/2027' } })

    await save(user)

    await waitFor(() => expect(location()).toBe('/fixos'))
    expect(bodiesOf(SAVE)).toEqual([
      {
        description: 'Aluguel',
        amount: '1500.00',
        dayOfMonth: 10,
        categoryId: 'c2',
        startsOn: '2026-01-10',
        version: 2,
      },
    ])
  })

  it('sends the version it loaded even after a background refresh brings a newer one', async () => {
    routes[SAVE] = () => Response.json(rent)
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...rent, amount: '1750.00', version: 3 })

    await queryClient.refetchQueries({ queryKey: ['recurring-rule', 'r1'] })
    await waitFor(() => expect(queryClient.getQueryData<RecurringRule>(['recurring-rule', 'r1'])?.version).toBe(3))
    await save(user)

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toEqual({
      description: 'Aluguel',
      amount: '1500.00',
      dayOfMonth: 5,
      categoryId: 'c2',
      startsOn: '2026-01-10',
      endsOn: '2027-06-30',
      version: 2,
    })
  })

  it('refreshes rules and transactions after saving', async () => {
    routes[SAVE] = () => Response.json(rent)
    const user = await openEdit()
    // A list left in the cache by another screen.
    queryClient.setQueryData(['recurring-rules'], [])
    queryClient.setQueryData(['transactions', '2026-12'], [])
    queryClient.setQueryData(['transaction', 't1'], {})
    routes[LIST] = () => deferred().promise

    await save(user)

    await waitFor(() => expect(location()).toBe('/fixos'))
    expect(countOf(ONE)).toBe(2)
    expect(queryClient.getQueryState(['recurring-rules'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['transactions', '2026-12'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['transaction', 't1'])?.isInvalidated).toBe(true)
  })

  it('opens with the current values after the rule changed elsewhere', async () => {
    routes[LIST] = () => Response.json([rent])
    const user = await openEdit()
    await user.click(screen.getByRole('link', { name: 'Voltar aos fixos' }))
    const link = await screen.findByRole('link', { name: 'Aluguel' })
    routes[ONE] = () => Response.json({ ...rent, amount: '1750.00' })

    await user.click(link)

    expect(await screen.findByLabelText('Valor')).toHaveValue('1.750,00')
  })

  it('keeps what was typed when a background refresh fails', async () => {
    const user = await openEdit()
    await user.type(field('Descrição'), ' novo')
    routes[ONE] = status(502)

    await queryClient.refetchQueries({ queryKey: ['recurring-rule'] })
    await waitFor(() => expect(queryClient.getQueryState(['recurring-rule', 'r1'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(field('Descrição')).toHaveValue('Aluguel novo')
  })

  it('shows the API message when the rule disappeared before saving', async () => {
    routes[SAVE] = () => {
      routes[ONE] = json(404, { detail: NOT_FOUND })
      return Response.json({ detail: NOT_FOUND }, { status: 404 })
    }
    const user = await openEdit()

    await save(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(NOT_FOUND)
    expect(field('Descrição')).toHaveValue('Aluguel')
    expect(screen.getByRole('link', { name: 'Voltar aos fixos' })).toBeInTheDocument()
  })

  it('asks before deleting, and cancelling deletes nothing', async () => {
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(screen.getByText(QUESTION)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByText(QUESTION)).not.toBeInTheDocument()
    expect(countOf(DELETE)).toBe(0)
  })

  it('deletes after confirmation, returns to the list and refreshes the transactions', async () => {
    routes[DELETE] = () => {
      routes[ONE] = json(404, { detail: NOT_FOUND })
      return new Response(null, { status: 204 })
    }
    const user = await openEdit()
    queryClient.setQueryData(['transactions', '2026-12'], [])

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    await waitFor(() => expect(location()).toBe('/fixos'))
    expect(countOf(DELETE)).toBe(1)
    expect(queryClient.getQueryState(['transactions', '2026-12'])?.isInvalidated).toBe(true)
  })

  it('says when the rule does not exist, with a way back', async () => {
    routes['GET /api/recurring-rules/r9'] = json(404, { detail: NOT_FOUND })
    await renderLoggedIn('/fixos/r9')

    expect(await screen.findByRole('alert')).toHaveTextContent(NOT_FOUND)
    expect(screen.getByRole('link', { name: 'Voltar aos fixos' })).toHaveAttribute('href', '/fixos')
  })

  it('offers to try again when loading fails', async () => {
    routes[ONE] = networkFailure
    const user = await renderLoggedIn('/fixos/r1')

    expect(await screen.findByText('Não foi possível carregar o lançamento fixo.')).toBeInTheDocument()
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
