import { describe, expect, it } from 'vitest'
import { formatAmount, parseAmount, toAmountInput } from './money'

describe('parseAmount', () => {
  it.each([
    ['1.234,56', '1234.56'],
    ['1234,5', '1234.5'],
    ['1.234', '1234'],
    ['1.234.567', '1234567'],
    ['12.50', '12.50'],
    ['12.5', '12.5'],
    ['1234,56', '1234.56'],
    [' R$ 10 ', '10'],
    ['R$ 1.234,56', '1234.56'],
  ])('reads %j as %j', (text, amount) => {
    expect(parseAmount(text)).toBe(amount)
  })

  it.each(['', '   ', 'abc', '1.23.4', '12,345', '-5', '1,2,3', '1234.567', '0.123', '1.234,5.6', '10 reais'])(
    'refuses %j instead of reinterpreting it',
    (text) => {
      expect(parseAmount(text)).toBeNull()
    },
  )
})

describe('formatAmount', () => {
  it('formats the string without going through a number', () => {
    expect(formatAmount('9999999999.99')).toBe('R$\u00a09.999.999.999,99')
  })
})

describe('toAmountInput', () => {
  it('uses the decimal comma and keeps the zeros', () => {
    expect(toAmountInput('1234.50')).toBe('1234,50')
  })
})
