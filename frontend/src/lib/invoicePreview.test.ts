import { describe, expect, it } from 'vitest'
import { firstInvoice, installmentHint, splitInstallments } from './invoicePreview'

describe('firstInvoice', () => {
  it.each([
    // closing, due, purchase, closes on, due on
    [25, 5, '2026-12-17', '2026-12-25', '2027-01-05'],
    [25, 5, '2026-12-24', '2026-12-25', '2027-01-05'],
    [25, 5, '2026-12-25', '2027-01-25', '2027-02-05'],
    [25, 5, '2026-12-31', '2027-01-25', '2027-02-05'],
    [31, 10, '2027-01-31', '2027-02-28', '2027-03-10'],
    [31, 10, '2027-01-30', '2027-01-31', '2027-02-10'],
    [3, 10, '2026-12-17', '2027-01-03', '2027-01-10'],
    [3, 10, '2026-12-02', '2026-12-03', '2026-12-10'],
    // closing 30 and due 31: April closes and is due on the 30th
    [30, 31, '2027-04-10', '2027-04-30', '2027-04-30'],
    // a leap February closes on the 29th
    [31, 5, '2028-02-10', '2028-02-29', '2028-03-05'],
  ])('closing %i, due %i, purchase %s: closes %s, due %s', (closingDay, dueDay, purchasedOn, closingOn, dueOn) => {
    expect(firstInvoice(closingDay, dueDay, purchasedOn)).toEqual({
      closingOn,
      dueOn,
      dueMonth: dueOn.slice(0, 7),
    })
  })
})

describe('splitInstallments', () => {
  it.each([
    ['100.00', 3, [3334, 3333, 3333]],
    ['600.00', 3, [20000, 20000, 20000]],
    ['100', 1, [10000]],
    ['10.5', 4, [264, 262, 262, 262]],
    ['0.10', 3, [4, 3, 3]],
  ])('splits %s in %i', (amount, count, expected) => {
    expect(splitInstallments(amount, count)).toEqual(expected)
  })

  it('refuses a part below one cent', () => {
    expect(splitInstallments('0.02', 3)).toBeNull()
  })

  it('keeps every digit of a large amount', () => {
    expect(splitInstallments('9999999999.99', 1)).toEqual([999999999999])
  })
})

describe('installmentHint', () => {
  const plain = (text: string | null) => text?.replaceAll('\u00a0', ' ')

  it('says the value when the installments are equal', () => {
    expect(plain(installmentHint('600.00', 3))).toBe('3x de R$ 200,00')
  })

  it('says the first and the others when they differ', () => {
    expect(plain(installmentHint('100.00', 3))).toBe('33,34 na primeira e 33,33 nas demais')
  })

  it('has no hint for one installment or an unusable amount', () => {
    expect(installmentHint('100.00', 1)).toBeNull()
    expect(installmentHint('0.02', 3)).toBeNull()
    expect(installmentHint(null, 3)).toBeNull()
  })
})
