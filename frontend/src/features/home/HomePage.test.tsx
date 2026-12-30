import { screen, waitFor, within } from '@testing-library/react'
// The page loads the chart on demand. Loaded up front so that no wait is timed against Recharts' first import.
import './EvolutionChart'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Agenda, AgendaItem, CategoryExpense, EvolutionMonth, Summary } from '../../api/dashboard'
import { countOf, deferred, networkFailure, queryClient, renderLoggedIn, requests, routes } from '../../test/renderApp'

const summary: Summary = {
  month: '2026-12',
  income: { expected: '5000.00', realized: '3200.50' },
  expense: { expected: '2500.00', realized: '3400.50' },
  result: { expected: '2500.00', realized: '-200.00' },
}

const rent: AgendaItem = {
  kind: 'TRANSACTION',
  id: 't1',
  description: 'Aluguel',
  dueOn: '2026-12-05',
  amount: '1500.00',
  type: 'EXPENSE',
}
const card: AgendaItem = {
  kind: 'INVOICE',
  id: 'i1',
  description: 'Fatura Nubank',
  dueOn: '2026-12-20',
  amount: '800.00',
  type: 'EXPENSE',
}
const pay: AgendaItem = {
  kind: 'TRANSACTION',
  id: 't2',
  description: 'Freela',
  dueOn: '2026-12-22',
  amount: '1200.00',
  type: 'INCOME',
}

const agenda: Agenda = { overdue: [rent], upcoming: [card, pay], committed: '4321.00' }

const evolution: EvolutionMonth[] = [
  { month: '2026-11', income: '4000.00', expense: '3100.00', result: '900.00' },
  { month: '2026-12', income: '5000.00', expense: '2500.00', result: '2500.00' },
]

const categories: CategoryExpense[] = [
  { categoryId: 'c1', name: 'Moradia', color: '#ff0000', amount: '1500.00' },
  { categoryId: 'c2', name: 'Alimentação', color: '#00ff00', amount: '750.00' },
]

const SUMMARY = 'GET /api/dashboard/summary?month=2026-12'
const AGENDA = 'GET /api/dashboard/agenda'
const EVOLUTION = 'GET /api/dashboard/evolution?month=2026-12'
const CATEGORIES = 'GET /api/dashboard/categories?month=2026-12'

function serves(options: { summary?: Summary; agenda?: Agenda } = {}) {
  routes[SUMMARY] = () => Response.json(options.summary ?? summary)
  routes[AGENDA] = () => Response.json(options.agenda ?? agenda)
  routes[EVOLUTION] = () => Response.json(evolution)
  routes[CATEGORIES] = () => Response.json(categories)
}

beforeEach(() => {
  // Only the date is faked, so waiting and timeouts keep working.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 17, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('HomePage', () => {
  it('greets the user and shows the current month with links to its neighbours', async () => {
    serves()
    await renderLoggedIn('/')

    expect(await screen.findByText('Olá, Ana')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Mês anterior/ })).toHaveAttribute('href', '/?mes=2026-11')
    expect(screen.getByRole('link', { name: /Próximo mês/ })).toHaveAttribute('href', '/?mes=2027-01')
  })

  it('asks for the month in the address', async () => {
    routes['GET /api/dashboard/summary?month=2027-01'] = () => Response.json({ ...summary, month: '2027-01' })
    routes[AGENDA] = () => Response.json(agenda)
    routes['GET /api/dashboard/evolution?month=2027-01'] = () => Response.json(evolution)
    routes['GET /api/dashboard/categories?month=2027-01'] = () => Response.json(categories)
    await renderLoggedIn('/?mes=2027-01')

    expect(await screen.findByRole('heading', { name: 'janeiro de 2027' })).toBeInTheDocument()
    await screen.findByRole('heading', { name: 'Entradas' })
    await screen.findByText('Moradia')
    expect(countOf('GET /api/dashboard/summary?month=2027-01')).toBe(1)
    expect(countOf('GET /api/dashboard/evolution?month=2027-01')).toBe(1)
    expect(countOf('GET /api/dashboard/categories?month=2027-01')).toBe(1)
  })

  it('falls back to the current month when the address month is invalid', async () => {
    serves()
    await renderLoggedIn('/?mes=abc')

    expect(await screen.findByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
    await screen.findByRole('heading', { name: 'Entradas' })
    expect(requests).toContain(SUMMARY)
  })

  it('shows the income, expense and result tiles with realized and expected amounts', async () => {
    serves()
    await renderLoggedIn('/')

    const income = (await screen.findByRole('heading', { name: 'Entradas' })).closest('section') as HTMLElement
    expect(within(income).getByText('Realizado')).toBeInTheDocument()
    expect(within(income).getByText('R$ 3.200,50')).toBeInTheDocument()
    expect(within(income).getByText('Previsto')).toBeInTheDocument()
    expect(within(income).getByText('R$ 5.000,00')).toBeInTheDocument()

    const expense = screen.getByRole('heading', { name: 'Saídas' }).closest('section') as HTMLElement
    expect(within(expense).getByText('R$ 3.400,50')).toBeInTheDocument()
    expect(within(expense).getByText('R$ 2.500,00')).toBeInTheDocument()

    const result = screen.getByRole('heading', { name: 'Resultado' }).closest('section') as HTMLElement
    expect(within(result).getByText('-R$ 200,00')).toBeInTheDocument()
    expect(within(result).getByText('R$ 2.500,00')).toBeInTheDocument()
  })

  it('lists overdue and upcoming items with links to their screens', async () => {
    serves()
    await renderLoggedIn('/')

    const overdue = (await screen.findByRole('heading', { name: 'Atrasados' })).closest('section') as HTMLElement
    const late = within(overdue).getByRole('link', { name: 'Aluguel' })
    expect(late).toHaveAttribute('href', '/lancamentos/t1')
    const lateRow = late.closest('li') as HTMLElement
    expect(within(lateRow).getByText('05/12/2026')).toBeInTheDocument()
    expect(within(lateRow).getByText('R$ 1.500,00')).toBeInTheDocument()
    expect(within(lateRow).getByText('Saída')).toBeInTheDocument()

    const upcoming = screen.getByRole('heading', { name: 'Próximos 7 dias' }).closest('section') as HTMLElement
    const invoice = within(upcoming).getByRole('link', { name: 'Fatura Nubank' })
    expect(invoice).toHaveAttribute('href', '/faturas/i1')
    expect(within(invoice.closest('li') as HTMLElement).getByText('20/12/2026')).toBeInTheDocument()
    const income = within(upcoming).getByRole('link', { name: 'Freela' })
    expect(income).toHaveAttribute('href', '/lancamentos/t2')
    const incomeRow = income.closest('li') as HTMLElement
    expect(within(incomeRow).getByText('Entrada')).toBeInTheDocument()
    expect(within(incomeRow).getByText('R$ 1.200,00')).toBeInTheDocument()
  })

  it('says so when nothing is overdue or upcoming', async () => {
    serves({ agenda: { overdue: [], upcoming: [], committed: '0.00' } })
    await renderLoggedIn('/')

    expect(await screen.findByText('Nada atrasado.')).toBeInTheDocument()
    expect(screen.getByText('Nada vence nos próximos 7 dias.')).toBeInTheDocument()
  })

  it('shows what is committed in future invoices', async () => {
    serves()
    await renderLoggedIn('/')

    const committed = (await screen.findByText('Comprometido em faturas futuras')).parentElement as HTMLElement
    expect(within(committed).getByText('R$ 4.321,00')).toBeInTheDocument()
  })

  it('keeps the agenda when the summary fails, and retries it', async () => {
    serves()
    routes[SUMMARY] = networkFailure
    const user = await renderLoggedIn('/')

    expect(await screen.findByText('Não foi possível carregar o resumo do mês.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Aluguel' })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar os vencimentos.')).not.toBeInTheDocument()

    routes[SUMMARY] = () => Response.json(summary)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByRole('heading', { name: 'Entradas' })).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.queryByText('Não foi possível carregar o resumo do mês.')).not.toBeInTheDocument(),
    )
  })

  it('keeps the summary when the agenda fails, and retries it', async () => {
    serves()
    routes[AGENDA] = networkFailure
    const user = await renderLoggedIn('/')

    expect(await screen.findByText('Não foi possível carregar os vencimentos.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Entradas' })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar o resumo do mês.')).not.toBeInTheDocument()

    routes[AGENDA] = () => Response.json(agenda)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByRole('link', { name: 'Aluguel' })).toBeInTheDocument()
  })

  it('shows the last 12 months and the expenses by category', async () => {
    serves()
    const user = await renderLoggedIn('/')

    expect(await screen.findByRole('heading', { name: 'Últimos 12 meses' })).toBeInTheDocument()
    await user.click(await screen.findByText('Ver tabela'))
    const table = screen.getByRole('table', { name: 'Últimos 12 meses' })
    expect(within(table).getByText('nov/2026')).toBeInTheDocument()
    expect(within(table).getByText('R$ 3.100,00')).toBeInTheDocument()

    expect(screen.getByRole('heading', { name: 'Despesas por categoria' })).toBeInTheDocument()
    const list = await screen.findByRole('list', { name: 'Despesas por categoria' })
    expect(within(list).getByText('Moradia')).toBeInTheDocument()
    expect(within(list).getByText('R$ 1.500,00')).toBeInTheDocument()
  })

  it('keeps the rest when the evolution fails, and retries it', async () => {
    serves()
    routes[EVOLUTION] = networkFailure
    const user = await renderLoggedIn('/')

    expect(await screen.findByText('Não foi possível carregar os últimos 12 meses.')).toBeInTheDocument()
    expect(await screen.findByText('Moradia')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Entradas' })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar as despesas por categoria.')).not.toBeInTheDocument()

    routes[EVOLUTION] = () => Response.json(evolution)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByRole('table', { name: 'Últimos 12 meses', hidden: true })).toBeInTheDocument()
  })

  it('keeps the rest when the categories fail, and retries them', async () => {
    serves()
    routes[CATEGORIES] = networkFailure
    const user = await renderLoggedIn('/')

    expect(await screen.findByText('Não foi possível carregar as despesas por categoria.')).toBeInTheDocument()
    expect(await screen.findByRole('table', { name: 'Últimos 12 meses', hidden: true })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar os últimos 12 meses.')).not.toBeInTheDocument()

    routes[CATEGORIES] = () => Response.json(categories)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByText('Moradia')).toBeInTheDocument()
  })

  it('keeps the numbers and warns when a refresh fails, in each part', async () => {
    serves()
    const user = await renderLoggedIn('/')
    await screen.findByText('Moradia')
    await screen.findByRole('link', { name: 'Aluguel' })
    await screen.findByRole('table', { name: 'Últimos 12 meses', hidden: true })
    await screen.findByRole('heading', { name: 'Entradas' })

    routes[SUMMARY] = networkFailure
    routes[AGENDA] = networkFailure
    routes[EVOLUTION] = networkFailure
    routes[CATEGORIES] = networkFailure
    await queryClient.refetchQueries({ queryKey: ['dashboard'] })

    expect(await screen.findAllByText('Não foi possível atualizar. Os dados podem estar desatualizados.')).toHaveLength(4)
    expect(screen.getByText('R$ 3.200,50')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Aluguel' })).toBeInTheDocument()
    expect(screen.getByText('Moradia')).toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Últimos 12 meses', hidden: true })).toBeInTheDocument()

    routes[AGENDA] = () => Response.json(agenda)
    const before = countOf(AGENDA)
    await user.click(screen.getAllByRole('button', { name: 'Tentar novamente' })[0])
    await waitFor(() => expect(countOf(AGENDA)).toBe(before + 1))
    await waitFor(() =>
      expect(screen.getAllByText('Não foi possível atualizar. Os dados podem estar desatualizados.')).toHaveLength(3),
    )
  })

  it('says that the last 12 months and the categories show planned values', async () => {
    serves()
    await renderLoggedIn('/')

    await screen.findByText('Moradia')
    expect(screen.getAllByText('Valores previstos: tudo o que vence no mês, menos o que foi pulado.')).toHaveLength(2)
  })

  it('gives the agenda its own heading, apart from the month', async () => {
    serves()
    await renderLoggedIn('/')

    expect(await screen.findByRole('heading', { level: 2, name: 'Vencimentos' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'Atrasados' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'Próximos 7 dias' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'Comprometido em faturas futuras' })).toBeInTheDocument()
    expect(await screen.findByRole('heading', { level: 3, name: 'Resumo do mês' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 4, name: 'Entradas' })).toBeInTheDocument()
    const headings = screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)
    expect(headings.indexOf('Vencimentos')).toBeLessThan(headings.indexOf('dezembro de 2026'))
  })

  it('drops the previous month figures and shows the loading state while the next month loads', async () => {
    serves()
    const next = deferred()
    routes['GET /api/dashboard/summary?month=2027-01'] = () => next.promise
    routes['GET /api/dashboard/evolution?month=2027-01'] = () => new Promise<Response>(() => {})
    routes['GET /api/dashboard/categories?month=2027-01'] = () => new Promise<Response>(() => {})
    const user = await renderLoggedIn('/')
    await screen.findByText('R$ 3.200,50')
    await screen.findByText('Moradia')

    await user.click(screen.getByRole('link', { name: /Próximo mês/ }))

    expect(await screen.findByRole('heading', { name: 'janeiro de 2027' })).toBeInTheDocument()
    expect(screen.queryByText('R$ 3.200,50')).not.toBeInTheDocument()
    expect(screen.queryByText('Moradia')).not.toBeInTheDocument()
    expect(screen.getByText('Carregando resumo...')).toBeInTheDocument()
    expect(screen.getByText('Carregando os últimos 12 meses...')).toBeInTheDocument()
    expect(screen.getByText('Carregando as despesas por categoria...')).toBeInTheDocument()
    next.resolve(Response.json({ ...summary, income: { expected: '1.00', realized: '2.00' } }))
    expect(await screen.findByText('R$ 2,00')).toBeInTheDocument()
  })
})
