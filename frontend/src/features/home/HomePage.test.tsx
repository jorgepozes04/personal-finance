import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Agenda, AgendaItem, Summary } from '../../api/dashboard'
import { countOf, networkFailure, renderLoggedIn, requests, routes } from '../../test/renderApp'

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

const SUMMARY = 'GET /api/dashboard/summary?month=2026-12'
const AGENDA = 'GET /api/dashboard/agenda'

function serves(options: { summary?: Summary; agenda?: Agenda } = {}) {
  routes[SUMMARY] = () => Response.json(options.summary ?? summary)
  routes[AGENDA] = () => Response.json(options.agenda ?? agenda)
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
    await renderLoggedIn('/?mes=2027-01')

    expect(await screen.findByRole('heading', { name: 'janeiro de 2027' })).toBeInTheDocument()
    await screen.findByRole('heading', { name: 'Entradas' })
    expect(countOf('GET /api/dashboard/summary?month=2027-01')).toBe(1)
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
    routes[SUMMARY] = networkFailure
    routes[AGENDA] = () => Response.json(agenda)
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
    routes[SUMMARY] = () => Response.json(summary)
    routes[AGENDA] = networkFailure
    const user = await renderLoggedIn('/')

    expect(await screen.findByText('Não foi possível carregar os vencimentos.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Entradas' })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar o resumo do mês.')).not.toBeInTheDocument()

    routes[AGENDA] = () => Response.json(agenda)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(await screen.findByRole('link', { name: 'Aluguel' })).toBeInTheDocument()
  })
})
