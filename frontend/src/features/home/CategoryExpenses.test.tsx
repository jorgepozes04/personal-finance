import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { CategoryExpense } from '../../api/dashboard'
import { CategoryExpenses } from './CategoryExpenses'

const categories: CategoryExpense[] = [
  { categoryId: 'c1', name: 'Moradia', color: '#ff0000', amount: '1500.00' },
  { categoryId: 'c2', name: 'Alimentação', color: '#00ff00', amount: '750.00' },
]

describe('CategoryExpenses', () => {
  it('lists each category in the order given, with its name, amount and color', () => {
    render(<CategoryExpenses categories={categories} />)

    const items = screen.getAllByRole('listitem')
    expect(items).toHaveLength(2)
    expect(within(items[0]).getByText('Moradia')).toBeInTheDocument()
    expect(within(items[0]).getByText('R$ 1.500,00')).toBeInTheDocument()
    expect(within(items[0]).getByTestId('swatch')).toHaveStyle({ backgroundColor: '#ff0000' })
    expect(within(items[1]).getByText('Alimentação')).toBeInTheDocument()
    expect(within(items[1]).getByText('R$ 750,00')).toBeInTheDocument()
    expect(within(items[1]).getByTestId('swatch')).toHaveStyle({ backgroundColor: '#00ff00' })
  })

  it('draws the first bar full and the others in proportion', () => {
    render(<CategoryExpenses categories={categories} />)

    const [first, second] = screen.getAllByTestId('bar')
    expect(first).toHaveStyle({ width: '100%' })
    expect(second).toHaveStyle({ width: '50%' })
  })

  it('says so when the month has no expenses', () => {
    render(<CategoryExpenses categories={[]} />)

    expect(screen.getByText('Nenhuma despesa neste mês.')).toBeInTheDocument()
    expect(screen.queryByRole('list')).not.toBeInTheDocument()
  })
})
