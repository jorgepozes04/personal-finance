import { describe, expect, it } from 'vitest'
import { formatAmount, maskAmount, parseAmount, toAmountInput } from './money'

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
  it.each([
    ['1234.50', '1.234,50'],
    ['0.05', '0,05'],
    ['10', '10,00'],
    ['12.5', '12,50'],
    ['9999999999.99', '9.999.999.999,99'],
  ])('shows %j as %j', (amount, text) => {
    expect(toAmountInput(amount)).toBe(text)
  })
})

describe('maskAmount', () => {
  it.each([
    ['5', '0,05'],
    ['50', '0,50'],
    ['1234', '12,34'],
    ['123456', '1.234,56'],
    ['1.234,567', '12.345,67'],
    ['0,0', ''],
    ['', ''],
    ['abc', ''],
    ['9999999999991', '9.999.999.999,99'],
  ])('turns %j into %j', (text, masked) => {
    expect(maskAmount(text)).toBe(masked)
  })
})
