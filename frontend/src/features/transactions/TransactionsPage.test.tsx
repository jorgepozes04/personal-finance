import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { Transaction } from '../../api/transactions'
import {
  bodiesOf,
  countOf,
  deferred,
  networkFailure,
  queryClient,
  renderLoggedIn,
  routes,
  status,
  type UserEvents,
} from '../../test/renderApp'

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false }
const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false }

const rent: Transaction = {
  id: 't1',
  description: 'Aluguel',
  amount: '1500.00',
  dueOn: '2026-12-05',
  settledOn: null,
  status: 'PENDING',
  category: housing,
  ruleId: null,
}
const pay: Transaction = {
  id: 't2',
  description: 'Salário de dezembro',
  amount: '5000.50',
  dueOn: '2026-12-01',
  settledOn: '2026-12-02',
  status: 'SETTLED',
  category: salary,
  ruleId: null,
}

const DECEMBER = 'GET /api/transactions?month=2026-12'
const NOVEMBER = 'GET /api/transactions?month=2026-11'

function serves(request: string, transactions: Transaction[]) {
  routes[request] = () => Response.json(transactions)
}

async function openList(transactions: Transaction[] = [rent, pay], path = '/lancamentos') {
  serves(DECEMBER, transactions)
  const user = await renderLoggedIn(path)
  await screen.findByRole('heading', { name: 'dezembro de 2026' })
  return user
}

const OUTDATED = 'Não foi possível atualizar. Os dados podem estar desatualizados.'

const row = (description: string) =>
  screen.getByText(description).closest('li') as HTMLElement
const location = () => screen.getByTestId('location').textContent

// Real browsers drop the focus from a button that becomes disabled, jsdom does not. The wait
// lets the disabled button be rendered first.
async function blurWhileDisabled() {
  await new Promise((resolve) => setTimeout(resolve, 20))
  if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
}

beforeEach(() => {
  // Only the date is faked, so waiting and timeouts keep working.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 17, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('transaction list', () => {
  it('is reachable from the navigation, before categories', async () => {
    serves(DECEMBER, [])
    routes['GET /api/categories'] = () => Response.json([])
    const user = await renderLoggedIn()

    const links = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link')
    expect(links.map((link) => link.textContent)).toEqual(['Início', 'Lançamentos', 'Fixos', 'Categorias'])
    await user.click(links[1])

    expect(await screen.findByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
  })

  it('shows each transaction with its category, due date, amount and situation', async () => {
    await openList()
    await screen.findByText('Aluguel')

    const expense = within(row('Aluguel'))
    expect(expense.getByText('Moradia')).toBeInTheDocument()
    expect(expense.getByText('Saída')).toBeInTheDocument()
    expect(expense.getByText('05/12/2026')).toBeInTheDocument()
    expect(expense.getByText(/R\$\s1\.500,00/)).toBeInTheDocument()
    expect(expense.getByText('Pendente')).toBeInTheDocument()
    const income = within(row('Salário de dezembro'))
    expect(income.getByText('Entrada')).toBeInTheDocument()
    expect(income.getByText(/R\$\s5\.000,50/)).toBeInTheDocument()
    expect(income.getByText('Recebido em 02/12/2026')).toBeInTheDocument()
  })

  it('links each transaction to its edit form', async () => {
    await openList()

    expect(await screen.findByRole('link', { name: 'Aluguel' })).toHaveAttribute('href', '/lancamentos/t1')
  })

  it('links to the creation form without prefilling anything', async () => {
    await openList([], '/lancamentos?mes=2026-12')

    expect(screen.getByRole('link', { name: 'Novo lançamento' })).toHaveAttribute('href', '/lancamentos/novo')
  })

  it('opens on the current month when mes is missing or invalid', async () => {
    await openList([], '/lancamentos?mes=2026-13')

    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
  })

  it('opens on the current month when mes is outside the range of the API', async () => {
    await openList([], '/lancamentos?mes=0000-01')

    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
  })

  it('does not link to months outside the range of the API', async () => {
    serves('GET /api/transactions?month=2000-01', [])
    serves('GET /api/transactions?month=2000-02', [])
    const user = await renderLoggedIn('/lancamentos?mes=2000-01')

    expect(await screen.findByRole('heading', { name: 'janeiro de 2000' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Mês anterior' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Próximo mês' }))

    expect(await screen.findByRole('link', { name: 'Mês anterior' })).toBeInTheDocument()
  })

  it('has no next month after the last one of the API', async () => {
    serves('GET /api/transactions?month=2100-12', [])
    await renderLoggedIn('/lancamentos?mes=2100-12')

    expect(await screen.findByRole('heading', { name: 'dezembro de 2100' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Próximo mês' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mês anterior' })).toBeInTheDocument()
  })

  it('moves between months', async () => {
    serves(NOVEMBER, [rent])
    serves('GET /api/transactions?month=2027-01', [])
    const user = await openList([])

    await user.click(screen.getByRole('link', { name: 'Mês anterior' }))

    expect(await screen.findByRole('heading', { name: 'novembro de 2026' })).toBeInTheDocument()
    expect(location()).toBe('/lancamentos?mes=2026-11')
    expect(await screen.findByText('Aluguel')).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Próximo mês' }))
    await user.click(screen.getByRole('link', { name: 'Próximo mês' }))

    expect(await screen.findByRole('heading', { name: 'janeiro de 2027' })).toBeInTheDocument()
    expect(location()).toBe('/lancamentos?mes=2027-01')
    expect(countOf('GET /api/transactions?month=2027-01')).toBe(1)
  })

  it('does not show the previous month under the new title while loading', async () => {
    const user = await openList([rent])
    await screen.findByText('Aluguel')
    routes[NOVEMBER] = () => deferred().promise

    await user.click(screen.getByRole('link', { name: 'Mês anterior' }))

    expect(await screen.findByText('Carregando...')).toBeInTheDocument()
    expect(screen.queryByText('Aluguel')).not.toBeInTheDocument()
  })

  it('says when the month is empty', async () => {
    await openList([])

    expect(await screen.findByText('Nenhum lançamento neste mês.')).toBeInTheDocument()
  })

  it('offers to try again when loading fails', async () => {
    routes[DECEMBER] = networkFailure
    const user = await renderLoggedIn('/lancamentos')

    expect(await screen.findByText('Não foi possível carregar os lançamentos.')).toBeInTheDocument()
    serves(DECEMBER, [rent])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Aluguel')).toBeInTheDocument()
  })

  it('keeps the list when a background refresh fails', async () => {
    await openList()
    await screen.findByText('Aluguel')
    routes[DECEMBER] = status(502)

    await queryClient.refetchQueries({ queryKey: ['transactions'] })
    await waitFor(() => expect(queryClient.getQueryState(['transactions', '2026-12'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByText('Aluguel')).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar os lançamentos.')).not.toBeInTheDocument()
  })

  it('warns that the list may be outdated until a refresh succeeds', async () => {
    await openList()
    await screen.findByText('Aluguel')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    routes[DECEMBER] = status(502)
    await queryClient.refetchQueries({ queryKey: ['transactions'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    serves(DECEMBER, [rent, pay])
    await queryClient.refetchQueries({ queryKey: ['transactions'] })

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  })

  it('keeps the warning and the focus on the button when trying again fails', async () => {
    const user = await openList()
    await screen.findByText('Aluguel')
    routes[DECEMBER] = status(502)
    await queryClient.refetchQueries({ queryKey: ['transactions'] })

    await user.click(await screen.findByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(countOf(DECEMBER)).toBe(3))
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(screen.getByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toHaveFocus()
  })
})

describe('settling', () => {
  const SETTLE = 'PUT /api/transactions/t1/settlement'

  function settlesRent() {
    routes[SETTLE] = () => {
      serves(DECEMBER, [{ ...rent, status: 'SETTLED', settledOn: '2026-12-17' }, pay])
      return Response.json({ ...rent, status: 'SETTLED', settledOn: '2026-12-17' })
    }
  }

  const openSettlement = async (user: UserEvents) =>
    user.click(await screen.findByRole('button', { name: 'Marcar como pago Aluguel' }))

  async function settleRent(user: UserEvents) {
    await openSettlement(user)
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))
  }

  it('settles an expense with the local day and offers to undo it', async () => {
    const user = await openList()
    settlesRent()

    await settleRent(user)

    expect(await within(row('Aluguel')).findByText('Pago em 17/12/2026')).toBeInTheDocument()
    expect(bodiesOf(SETTLE)).toEqual([{ settledOn: '2026-12-17' }])
    expect(screen.getByRole('button', { name: 'Desfazer Aluguel' })).toBeInTheDocument()
  })

  it('calls an income received', async () => {
    const user = await openList([{ ...pay, status: 'PENDING', settledOn: null }])
    routes['PUT /api/transactions/t2/settlement'] = () => Response.json({})

    await user.click(await screen.findByRole('button', { name: 'Marcar como recebido Salário de dezembro' }))
    expect(screen.getByLabelText('Data do recebimento')).toHaveValue('2026-12-17')
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    await waitFor(() => expect(bodiesOf('PUT /api/transactions/t2/settlement')).toEqual([{ settledOn: '2026-12-17' }]))
  })

  it('undoes a settlement', async () => {
    const user = await openList()
    routes['DELETE /api/transactions/t2/settlement'] = () => {
      serves(DECEMBER, [rent, { ...pay, status: 'PENDING', settledOn: null }])
      return Response.json({ ...pay, status: 'PENDING', settledOn: null })
    }

    await user.click(await screen.findByRole('button', { name: 'Desfazer Salário de dezembro' }))

    expect(await within(row('Salário de dezembro')).findByText('Pendente')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Marcar como recebido Salário de dezembro' })).toBeInTheDocument()
  })

  it('disables the buttons while the request runs', async () => {
    const user = await openList()
    const request = deferred()
    routes[SETTLE] = () => request.promise

    await settleRent(user)

    expect(screen.getByRole('button', { name: 'Marcar como pago Aluguel' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Confirmar' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled()
    serves(DECEMBER, [{ ...rent, status: 'SETTLED', settledOn: '2026-12-17' }, pay])
    request.resolve(Response.json({}))
    await within(row('Aluguel')).findByText('Pago em 17/12/2026')
  })

  it('keeps the focus on the button after settling and after undoing', async () => {
    const user = await openList()
    routes[SETTLE] = async () => {
      await blurWhileDisabled()
      serves(DECEMBER, [{ ...rent, status: 'SETTLED', settledOn: '2026-12-17' }, pay])
      return Response.json({})
    }
    routes['DELETE /api/transactions/t1/settlement'] = async () => {
      await blurWhileDisabled()
      serves(DECEMBER, [rent, pay])
      return Response.json({})
    }

    await settleRent(user)
    const undo = await screen.findByRole('button', { name: 'Desfazer Aluguel' })
    await waitFor(() => expect(undo).toHaveFocus())
    await user.click(undo)

    const settle = await screen.findByRole('button', { name: 'Marcar como pago Aluguel' })
    await waitFor(() => expect(settle).toHaveFocus())
  })

  it('asks for the date before settling, starting from today', async () => {
    const user = await openList()

    await openSettlement(user)

    const date = screen.getByLabelText('Data do pagamento')
    expect(date).toHaveValue('2026-12-17')
    expect(date).toHaveFocus()
    expect(countOf(SETTLE)).toBe(0)
  })

  it('settles with the chosen date', async () => {
    const user = await openList()
    routes[SETTLE] = () => {
      serves(DECEMBER, [{ ...rent, status: 'SETTLED', settledOn: '2026-12-14' }, pay])
      return Response.json({})
    }
    await openSettlement(user)

    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '2026-12-14' } })
    await user.keyboard('{Enter}')

    expect(await within(row('Aluguel')).findByText('Pago em 14/12/2026')).toBeInTheDocument()
    expect(bodiesOf(SETTLE)).toEqual([{ settledOn: '2026-12-14' }])
    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
  })

  it('refuses an empty date without calling the API', async () => {
    const user = await openList()
    await openSettlement(user)

    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '' } })
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    const date = screen.getByLabelText('Data do pagamento')
    expect(date).toHaveAccessibleDescription('Informe uma data válida.')
    expect(date).toHaveFocus()
    expect(countOf(SETTLE)).toBe(0)
  })

  it('cancels without settling and gives the focus back', async () => {
    const user = await openList()
    await openSettlement(user)

    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Marcar como pago Aluguel' })).toHaveFocus()
    expect(countOf(SETTLE)).toBe(0)
  })

  it('shows a refused date beside the field and leaves the row pending', async () => {
    const user = await openList()
    routes[SETTLE] = async () => {
      await blurWhileDisabled()
      return Response.json(
        { status: 400, title: 'Bad Request', errors: { settledOn: 'A data não pode estar no futuro.' } },
        { status: 400 },
      )
    }

    await settleRent(user)

    const date = screen.getByLabelText('Data do pagamento')
    await waitFor(() => expect(date).toHaveAccessibleDescription('A data não pode estar no futuro.'))
    expect(date).toHaveFocus()
    expect(within(row('Aluguel')).getByText('Pendente')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Confirmar' })).toBeEnabled()
  })

  it('keeps the chosen date and the focus when the request fails, and forgets the error on cancel', async () => {
    const user = await openList()
    routes[SETTLE] = async () => {
      await blurWhileDisabled()
      return new Response(null, { status: 502 })
    }
    await openSettlement(user)
    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '2026-12-14' } })

    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Confirmar' })).toHaveFocus())
    expect(screen.getByLabelText('Data do pagamento')).toHaveValue('2026-12-14')
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows a failure to undo', async () => {
    const user = await openList()
    routes['DELETE /api/transactions/t2/settlement'] = status(502)

    await user.click(await screen.findByRole('button', { name: 'Desfazer Salário de dezembro' }))

    expect(await within(row('Salário de dezembro')).findByRole('alert')).toBeInTheDocument()
  })

  it('warns when the list cannot be refreshed after settling, and trying again shows it as paid', async () => {
    const user = await openList()
    routes[SETTLE] = async () => {
      await blurWhileDisabled()
      routes[DECEMBER] = status(502)
      return Response.json({ ...rent, status: 'SETTLED', settledOn: '2026-12-17' })
    }

    await settleRent(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    await waitFor(() => expect(screen.getByRole('button', { name: 'Marcar como pago Aluguel' })).toHaveFocus())
    serves(DECEMBER, [{ ...rent, status: 'SETTLED', settledOn: '2026-12-17' }, pay])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await within(row('Aluguel')).findByText('Pago em 17/12/2026')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toHaveFocus()
  })

  it('shows the API message and refreshes the list when the transaction no longer exists', async () => {
    const user = await openList()
    routes[SETTLE] = () => {
      serves(DECEMBER, [pay])
      return Response.json({ detail: 'Lançamento não encontrado.' }, { status: 404 })
    }

    await settleRent(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Lançamento não encontrado.')
    await waitFor(() => expect(screen.queryByText('Aluguel')).not.toBeInTheDocument())
    expect(countOf(DECEMBER)).toBe(2)
    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toHaveFocus()
  })
})
