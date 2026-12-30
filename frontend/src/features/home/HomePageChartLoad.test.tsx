import { screen } from '@testing-library/react'
// Loaded up front so that the retry is not timed against Recharts' first import.
import 'recharts'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { renderLoggedIn, routes } from '../../test/renderApp'

// Kept apart from the other HomePage tests: the mock below replaces the chart module for the whole file.
const chunk = vi.hoisted(() => ({ fails: true }))

vi.mock('./EvolutionChart', async (importOriginal) => {
  if (chunk.fails) throw new Error('Failed to fetch dynamically imported module')
  return importOriginal()
})

const amounts = { expected: '1.00', realized: '1.00' }

beforeEach(() => {
  const month = new URLSearchParams({ month: '2026-12' }).toString()
  routes[`GET /api/dashboard/summary?${month}`] = () =>
    Response.json({ month: '2026-12', income: amounts, expense: amounts, result: amounts })
  routes['GET /api/dashboard/agenda'] = () => Response.json({ overdue: [], upcoming: [], committed: '0.00' })
  routes[`GET /api/dashboard/evolution?${month}`] = () =>
    Response.json([{ month: '2026-12', income: '1.00', expense: '1.00', result: '0.00' }])
  routes[`GET /api/dashboard/categories?${month}`] = () => Response.json([])
})

describe('HomePage chart loading', () => {
  it('chartLoadFailureKeepsTheRestOfTheHomePage', async () => {
    // React reports the error the boundary catches.
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {})
    const user = await renderLoggedIn('/?mes=2026-12')

    expect(await screen.findByText('Não foi possível carregar o gráfico.')).toHaveAttribute('role', 'alert')
    expect(await screen.findByRole('heading', { name: 'Entradas' })).toBeInTheDocument()
    expect(await screen.findByText('Nada atrasado.')).toBeInTheDocument()
    expect(await screen.findByText('Nenhuma despesa neste mês.')).toBeInTheDocument()
    consoleError.mockRestore()

    chunk.fails = false
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('table', { name: 'Últimos 12 meses', hidden: true })).toBeInTheDocument()
    expect(screen.queryByText('Não foi possível carregar o gráfico.')).not.toBeInTheDocument()
  })
})
