import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { RecurringRule } from '../../api/recurringRules'
import {
  countOf,
  deferred,
  networkFailure,
  queryClient,
  renderLoggedIn,
  routes,
  status,
} from '../../test/renderApp'

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false, version: 0 }
const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false, version: 0 }

const rent: RecurringRule = {
  id: 'r1',
  description: 'Aluguel',
  amount: '1500.00',
  dayOfMonth: 5,
  startsOn: '2026-12-21',
  endsOn: null,
  category: housing,
  version: 0,
}
const pay: RecurringRule = {
  id: 'r2',
  description: 'Pagamento',
  amount: '5000.50',
  dayOfMonth: 31,
  startsOn: '2026-12-21',
  endsOn: '2027-06-30',
  category: salary,
  version: 0,
}

const LIST = 'GET /api/recurring-rules'
const OUTDATED = 'Não foi possível atualizar. Os dados podem estar desatualizados.'

function serves(rules: RecurringRule[]) {
  routes[LIST] = () => Response.json(rules)
}

async function openList(rules: RecurringRule[] = [rent, pay]) {
  serves(rules)
  const user = await renderLoggedIn('/fixos')
  await waitFor(() => expect(screen.queryByText('Carregando...')).not.toBeInTheDocument())
  return user
}

const row = (description: string) => screen.getByText(description).closest('li') as HTMLElement

beforeEach(() => {
  // Only the date is faked, so waiting and timeouts keep working.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 21, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('recurring rule list', () => {
  it('is reachable from the navigation, between transactions and categories', async () => {
    serves([])
    const user = await renderLoggedIn()

    const links = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link')
    expect(links.map((link) => link.textContent)).toEqual(['Início', 'Lançamentos', 'Fixos', 'Cartões', 'Categorias'])
    await user.click(links[2])

    expect(await screen.findByRole('heading', { name: 'Fixos' })).toBeInTheDocument()
  })

  it('shows each rule with its type, category, amount, day and period', async () => {
    await openList()

    const expense = within(row('Aluguel'))
    expect(expense.getByText('Saída')).toBeInTheDocument()
    expect(expense.getByText('Moradia')).toBeInTheDocument()
    expect(expense.getByText(/R\$\s1\.500,00/)).toBeInTheDocument()
    expect(expense.getByText('Todo dia 5')).toBeInTheDocument()
    expect(expense.getByText('Desde 21/12/2026')).toBeInTheDocument()
    const income = within(row('Pagamento'))
    expect(income.getByText('Entrada')).toBeInTheDocument()
    expect(income.getByText('Salário')).toBeInTheDocument()
    expect(income.getByText(/R\$\s5\.000,50/)).toBeInTheDocument()
    expect(income.getByText('Todo dia 31')).toBeInTheDocument()
    expect(income.getByText('De 21/12/2026 a 30/06/2027')).toBeInTheDocument()
  })

  it('links to the edit and creation forms', async () => {
    await openList()

    expect(screen.getByRole('link', { name: 'Aluguel' })).toHaveAttribute('href', '/fixos/r1')
    expect(screen.getByRole('link', { name: 'Novo fixo' })).toHaveAttribute('href', '/fixos/novo')
  })

  it('keeps ended rules apart, collapsed, and one that ends today with the others', async () => {
    const user = await openList([
      { ...rent, startsOn: '2026-01-01', endsOn: '2026-12-21' },
      { ...pay, startsOn: '2026-01-01', endsOn: '2026-12-20' },
    ])

    const ended = within(screen.getByRole('region', { name: 'Encerrados' }))
    expect(ended.getByText('Pagamento')).not.toBeVisible()
    expect(ended.queryByText('Aluguel')).not.toBeInTheDocument()
    expect(screen.getByText('Aluguel')).toBeVisible()
    await user.click(ended.getByText('Encerrados (1)'))

    expect(ended.getByRole('link', { name: 'Pagamento' })).toBeVisible()
    expect(ended.getByText('De 01/01/2026 a 20/12/2026')).toBeInTheDocument()
  })

  it('has no ended section when no rule has ended', async () => {
    await openList()

    expect(screen.queryByRole('region', { name: 'Encerrados' })).not.toBeInTheDocument()
  })

  it('says when there are no rules', async () => {
    await openList([])

    expect(screen.getByText('Nenhum lançamento fixo.')).toBeInTheDocument()
  })

  it('does not say there are no rules when all of them have ended', async () => {
    await openList([{ ...rent, startsOn: '2026-01-01', endsOn: '2026-11-30' }])

    expect(screen.queryByText('Nenhum lançamento fixo.')).not.toBeInTheDocument()
    expect(screen.getByText('Nenhum fixo em andamento.')).toBeInTheDocument()
  })

  it('shows progress while loading', async () => {
    routes[LIST] = () => deferred().promise
    await renderLoggedIn('/fixos')

    expect(await screen.findByText('Carregando...')).toBeInTheDocument()
  })

  it('offers to try again when loading fails', async () => {
    routes[LIST] = networkFailure
    const user = await renderLoggedIn('/fixos')

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os lançamentos fixos.')
    serves([rent])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Aluguel')).toBeInTheDocument()
  })

  it('keeps the list and warns when a background refresh fails, until one succeeds', async () => {
    const user = await openList()
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['recurring-rules'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByText('Aluguel')).toBeInTheDocument()
    serves([rent])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.queryByText('Pagamento')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Fixos' })).toHaveFocus()
  })

  it('keeps the warning and the focus on the button when trying again fails', async () => {
    const user = await openList()
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['recurring-rules'] })

    await user.click(await screen.findByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(countOf(LIST)).toBe(3))
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(screen.getByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toHaveFocus()
  })
})
