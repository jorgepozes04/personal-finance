import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { Invoice } from '../../api/invoices'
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

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false, version: 0 }
const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false, version: 0 }

const rent: Transaction = {
  id: 't1',
  description: 'Aluguel',
  amount: '1500.00',
  dueOn: '2026-12-05',
  settledOn: null,
  status: 'PENDING',
  category: housing,
  ruleId: null,
  version: 0,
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
  version: 0,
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

// Months without invoices, unless a test says otherwise.
function withoutInvoices() {
  for (const month of ['2026-10', '2026-11', '2026-12', '2027-01', '2027-02']) {
    routes[`GET /api/invoices?month=${month}`] = () => Response.json([])
  }
}

beforeEach(() => {
  withoutInvoices()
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
    expect(links.map((link) => link.textContent)).toEqual(['Início', 'Lançamentos', 'Fixos', 'Cartões', 'Categorias'])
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
    expect(screen.getByLabelText('Data do recebimento')).toHaveValue('17/12/2026')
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
    expect(date).toHaveValue('17/12/2026')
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

    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '14/12/2026' } })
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
    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '14/12/2026' } })

    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Confirmar' })).toHaveFocus())
    expect(screen.getByLabelText('Data do pagamento')).toHaveValue('14/12/2026')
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

describe('occurrences of a recurring rule', () => {
  const SKIP = 'PUT /api/transactions/t1/skip'
  const UNSKIP = 'DELETE /api/transactions/t1/skip'
  const SETTLE = 'PUT /api/transactions/t1/settlement'
  const occurrence: Transaction = { ...rent, ruleId: 'r1' }
  const skipped: Transaction = { ...occurrence, status: 'SKIPPED' }
  const settled: Transaction = { ...occurrence, status: 'SETTLED', settledOn: '2026-12-10' }

  // What the row offers, in order, without the description that each name ends with.
  const buttons = () =>
    within(row('Aluguel')).getAllByRole('button').map((button) => button.textContent)
  const button = (name: string) => screen.getByRole('button', { name })

  function answers(request: string, after: Transaction, response = () => Response.json(after)) {
    routes[request] = async () => {
      await blurWhileDisabled()
      serves(DECEMBER, [after, pay])
      return response()
    }
  }
  const conflict = (detail: string) => () => Response.json({ detail }, { status: 409 })

  it('is marked as fixed, unlike an ordinary transaction', async () => {
    await openList([occurrence, pay])
    await screen.findByText('Aluguel')

    expect(within(row('Aluguel')).getByText('Fixo')).toBeInTheDocument()
    expect(within(row('Salário de dezembro')).queryByText('Fixo')).not.toBeInTheDocument()
  })

  it('offers to skip only a pending occurrence', async () => {
    await openList([
      occurrence,
      { ...settled, id: 't3', description: 'Internet' },
      { ...rent, id: 't4', description: 'Padaria' },
    ])
    await screen.findByText('Aluguel')

    expect(screen.getAllByRole('button', { name: /^Pular/ })).toEqual([button('Pular Aluguel')])
  })

  it('skips and reactivates, keeping the focus on the button', async () => {
    const user = await openList([occurrence, pay])
    answers(SKIP, skipped)
    answers(UNSKIP, occurrence)

    await user.click(await screen.findByRole('button', { name: 'Pular Aluguel' }))

    expect(await within(row('Aluguel')).findByText('Pulado')).toBeInTheDocument()
    expect(within(row('Aluguel')).queryByText('Pendente')).not.toBeInTheDocument()
    expect(buttons()).toEqual(['Reativar'])
    await waitFor(() => expect(button('Reativar Aluguel')).toHaveFocus())
    await user.click(button('Reativar Aluguel'))

    expect(await within(row('Aluguel')).findByText('Pendente')).toBeInTheDocument()
    expect(buttons()).toEqual(['Pular', 'Marcar como pago'])
    await waitFor(() => expect(button('Pular Aluguel')).toHaveFocus())
    expect(countOf(SKIP)).toBe(1)
    expect(countOf(UNSKIP)).toBe(1)
  })

  it('disables every button of the row while skipping', async () => {
    const user = await openList([occurrence, pay])
    const request = deferred()
    routes[SKIP] = () => request.promise

    await user.click(await screen.findByRole('button', { name: 'Pular Aluguel' }))

    await waitFor(() => expect(button('Pular Aluguel')).toBeDisabled())
    expect(button('Marcar como pago Aluguel')).toBeDisabled()
    expect(button('Desfazer Salário de dezembro')).toBeEnabled()
    serves(DECEMBER, [skipped, pay])
    request.resolve(Response.json(skipped))
    await waitFor(() => expect(button('Reativar Aluguel')).toBeEnabled())
  })

  it('cannot be skipped while it is being settled', async () => {
    const user = await openList([occurrence, pay])
    const request = deferred()
    routes[SETTLE] = () => request.promise
    await user.click(await screen.findByRole('button', { name: 'Marcar como pago Aluguel' }))
    await user.click(button('Confirmar'))

    await waitFor(() => expect(button('Pular Aluguel')).toBeDisabled())
    serves(DECEMBER, [settled, pay])
    request.resolve(Response.json(settled))

    await within(row('Aluguel')).findByText('Pago em 10/12/2026')
    expect(buttons()).toEqual(['Desfazer'])
  })

  it('closes the date form when skipping, and it stays closed after reactivating', async () => {
    const user = await openList([occurrence, pay])
    const request = deferred()
    routes[SKIP] = () => request.promise
    answers(UNSKIP, occurrence)
    await user.click(await screen.findByRole('button', { name: 'Marcar como pago Aluguel' }))
    expect(screen.getByLabelText('Data do pagamento')).toBeInTheDocument()

    await user.click(button('Pular Aluguel'))

    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
    serves(DECEMBER, [skipped, pay])
    request.resolve(Response.json(skipped))
    await user.click(await screen.findByRole('button', { name: 'Reativar Aluguel' }))
    await screen.findByRole('button', { name: 'Pular Aluguel' })
    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
  })

  it('shows why it was not skipped and refreshes when it was settled elsewhere', async () => {
    const user = await openList([occurrence, pay])
    answers(SKIP, settled, conflict('Desfaça o pagamento ou recebimento antes de pular.'))

    await user.click(await screen.findByRole('button', { name: 'Pular Aluguel' }))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent(
      'Desfaça o pagamento ou recebimento antes de pular.',
    )
    expect(within(row('Aluguel')).getByText('Pago em 10/12/2026')).toBeInTheDocument()
    expect(buttons()).toEqual(['Desfazer'])
    await waitFor(() => expect(button('Desfazer Aluguel')).toHaveFocus())
    expect(countOf(DECEMBER)).toBe(2)
  })

  it('shows why it was not settled and refreshes when it was skipped elsewhere', async () => {
    const user = await openList([occurrence, pay])
    answers(SETTLE, skipped, conflict('Reative o lançamento antes de quitá-lo.'))
    answers(UNSKIP, occurrence)
    await user.click(await screen.findByRole('button', { name: 'Marcar como pago Aluguel' }))
    await user.click(button('Confirmar'))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent(
      'Reative o lançamento antes de quitá-lo.',
    )
    expect(within(row('Aluguel')).getByText('Pulado')).toBeInTheDocument()
    expect(buttons()).toEqual(['Reativar'])
    await waitFor(() => expect(button('Reativar Aluguel')).toHaveFocus())
    await user.click(button('Reativar Aluguel'))

    await waitFor(() => expect(button('Pular Aluguel')).toHaveFocus())
    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows a failure to skip and gives the focus back', async () => {
    const user = await openList([occurrence, pay])
    answers(SKIP, occurrence, () => new Response(null, { status: 502 }))

    await user.click(await screen.findByRole('button', { name: 'Pular Aluguel' }))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(button('Pular Aluguel')).toHaveFocus())
    expect(countOf(DECEMBER)).toBe(1)
  })

  it('shows the values the month came back with', async () => {
    const user = await openList([skipped, pay])
    answers(UNSKIP, { ...occurrence, amount: '1800.00', dueOn: '2026-12-20' })

    await user.click(await screen.findByRole('button', { name: 'Reativar Aluguel' }))

    expect(await within(row('Aluguel')).findByText(/R\$\s1\.800,00/)).toBeInTheDocument()
    expect(within(row('Aluguel')).getByText('20/12/2026')).toBeInTheDocument()
  })

  it('shows a failure to reactivate and gives the focus back', async () => {
    const user = await openList([skipped, pay])
    answers(UNSKIP, skipped, () => new Response(null, { status: 502 }))

    await user.click(await screen.findByRole('button', { name: 'Reativar Aluguel' }))

    expect(await within(row('Aluguel')).findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    expect(within(row('Aluguel')).getByText('Pulado')).toBeInTheDocument()
    expect(buttons()).toEqual(['Reativar'])
    await waitFor(() => expect(button('Reativar Aluguel')).toHaveFocus())
    expect(countOf(DECEMBER)).toBe(1)
  })

  it('reactivates a skipped month left by a deleted rule, which cannot be skipped again', async () => {
    const user = await openList([{ ...skipped, ruleId: null }, pay])
    answers(UNSKIP, rent)

    await user.click(await screen.findByRole('button', { name: 'Reativar Aluguel' }))

    expect(await within(row('Aluguel')).findByText('Pendente')).toBeInTheDocument()
    expect(buttons()).toEqual(['Marcar como pago'])
    await waitFor(() => expect(button('Marcar como pago Aluguel')).toHaveFocus())
    expect(countOf(UNSKIP)).toBe(1)
  })

  it('shows the API message and refreshes the list when it no longer exists', async () => {
    const user = await openList([occurrence, pay])
    routes[SKIP] = async () => {
      await blurWhileDisabled()
      serves(DECEMBER, [pay])
      return Response.json({ detail: 'Lançamento não encontrado.' }, { status: 404 })
    }

    await user.click(await screen.findByRole('button', { name: 'Pular Aluguel' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Lançamento não encontrado.')
    await waitFor(() => expect(screen.queryByText('Aluguel')).not.toBeInTheDocument())
    expect(countOf(DECEMBER)).toBe(2)
    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toHaveFocus()
  })
})

describe('invoices of the month', () => {
  const DECEMBER_INVOICES = 'GET /api/invoices?month=2026-12'
  const nubank: Invoice = {
    id: 'i1',
    cardId: 'k1',
    cardName: 'Nubank',
    dueMonth: '2026-12',
    closingOn: '2026-11-25',
    dueOn: '2026-12-05',
    paidOn: null,
    total: '1234.50',
    status: 'OVERDUE',
  }
  const inter: Invoice = { ...nubank, id: 'i2', cardId: 'k2', cardName: 'Inter', total: '10.00', status: 'PAID', paidOn: '2026-12-04' }

  it('shows each invoice with its total, due date and status, linked to it', async () => {
    routes[DECEMBER_INVOICES] = () => Response.json([inter, nubank])
    await openList()

    const section = await screen.findByRole('region', { name: 'Faturas' })
    const link = within(section).getByRole('link', { name: 'Nubank' })
    expect(link).toHaveAttribute('href', '/faturas/i1')
    const item = link.closest('li') as HTMLElement
    expect(item.textContent?.replaceAll('\u00a0', ' ')).toContain('R$ 1.234,50')
    expect(item).toHaveTextContent('Vence 05/12/2026')
    expect(item).toHaveTextContent('Vencida')
    expect(within(section).getAllByRole('listitem').map((entry) => entry.textContent)).toEqual([
      expect.stringContaining('Inter'),
      expect.stringContaining('Nubank'),
    ])
    expect(within(section).getByRole('link', { name: 'Inter' }).closest('li')).toHaveTextContent('Paga')
  })

  it('does not show the section for a month without invoices', async () => {
    await openList()

    expect(screen.queryByRole('region', { name: 'Faturas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Faturas' })).not.toBeInTheDocument()
  })

  it('asks for the invoices of the month shown', async () => {
    routes['GET /api/invoices?month=2026-11'] = () => Response.json([{ ...nubank, dueMonth: '2026-11' }])
    serves(NOVEMBER, [])
    await renderLoggedIn('/lancamentos?mes=2026-11')

    expect(await screen.findByRole('link', { name: 'Nubank' })).toBeInTheDocument()
    expect(countOf(DECEMBER_INVOICES)).toBe(0)
  })

  it('keeps the transactions when the invoices cannot be loaded', async () => {
    routes[DECEMBER_INVOICES] = networkFailure
    await openList()

    expect(await screen.findByText('Não foi possível carregar as faturas.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Aluguel' })).toBeInTheDocument()
  })

  it('tries the invoices again', async () => {
    routes[DECEMBER_INVOICES] = networkFailure
    const user = await openList()
    await screen.findByText('Não foi possível carregar as faturas.')

    routes[DECEMBER_INVOICES] = () => Response.json([nubank])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('link', { name: 'Nubank' })).toBeInTheDocument()
  })

  it.each([
    ['some invoices', [nubank]],
    ['no invoices', []],
  ])('showsWhenRefreshingMonthInvoicesFails with %s', async (_, invoices) => {
    routes[DECEMBER_INVOICES] = () => Response.json(invoices)
    const user = await openList()
    await waitFor(() => expect(screen.queryByText('Carregando faturas...')).not.toBeInTheDocument())
    routes[DECEMBER_INVOICES] = status(502)
    await queryClient.refetchQueries({ queryKey: ['invoices', '2026-12'] })

    const section = await screen.findByRole('region', { name: 'Faturas' })
    expect(within(section).getByRole('alert')).toHaveTextContent(OUTDATED)
    expect(within(section).queryAllByRole('listitem')).toHaveLength(invoices.length)
    routes[DECEMBER_INVOICES] = () => Response.json(invoices)
    await user.click(within(section).getByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { name: /dezembro/i })).toHaveFocus()
  })

  it('keeps the invoices when the transactions cannot be loaded', async () => {
    routes[DECEMBER_INVOICES] = () => Response.json([nubank])
    routes[DECEMBER] = networkFailure
    await renderLoggedIn('/lancamentos')

    expect(await screen.findByText('Não foi possível carregar os lançamentos.')).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Nubank' })).toBeInTheDocument()
  })
})
