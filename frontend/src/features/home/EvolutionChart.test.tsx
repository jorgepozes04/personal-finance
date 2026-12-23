import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import type { EvolutionMonth } from '../../api/dashboard'
import { EvolutionChart } from './EvolutionChart'

const months: EvolutionMonth[] = [
  { month: '2026-12', income: '5000.00', expense: '2500.50', result: '2499.50' },
  { month: '2027-01', income: '1000.00', expense: '1200.00', result: '-200.00' },
]

// Intl separates "R$" from the digits with a no-break space.
const textOf = (cell: HTMLElement) => cell.textContent?.replaceAll('\u00a0', ' ')

describe('EvolutionChart', () => {
  it('has a table with the same data, one row per month', async () => {
    render(<EvolutionChart months={months} />)
    await userEvent.click(screen.getByText('Ver tabela'))

    const table = screen.getByRole('table', { name: 'Últimos 12 meses' })
    const headers = within(table).getAllByRole('columnheader').map((header) => header.textContent)
    expect(headers).toEqual(['Mês', 'Entradas', 'Saídas', 'Resultado'])

    const rows = within(table).getAllByRole('row').slice(1)
    expect(rows).toHaveLength(2)
    const first = within(rows[0]).getAllByRole('cell').map(textOf)
    expect(first).toEqual(['dez/2026', 'R$ 5.000,00', 'R$ 2.500,50', 'R$ 2.499,50'])
    const second = within(rows[1]).getAllByRole('cell').map(textOf)
    expect(second).toEqual(['jan/2027', 'R$ 1.000,00', 'R$ 1.200,00', '-R$ 200,00'])
  })

  it('keeps the table in the page, closed until asked for', () => {
    render(<EvolutionChart months={months} />)

    expect(screen.getByRole('table', { name: 'Últimos 12 meses', hidden: true })).toBeInTheDocument()
    expect(screen.getByText('Ver tabela').closest('details')).not.toHaveAttribute('open')
  })

  it('names the two series in a legend', () => {
    const { container } = render(<EvolutionChart months={months} />)
    const chart = container.querySelector('[aria-hidden="true"]') as HTMLElement

    expect(within(chart).getByText('Entradas')).toBeInTheDocument()
    expect(within(chart).getByText('Saídas')).toBeInTheDocument()
  })

  it('hides the drawing from assistive technology, since the table says the same', () => {
    const { container } = render(<EvolutionChart months={months} />)

    const chart = container.querySelector('[aria-hidden="true"]') as HTMLElement
    expect(chart.querySelector('svg')).not.toBeNull()
    expect(within(chart).queryByRole('table', { hidden: true })).toBeNull()
  })
})
