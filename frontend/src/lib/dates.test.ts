import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  addMonths,
  currentMonth,
  daysIn,
  firstDueDate,
  formatDate,
  formatMonth,
  formatPeriod,
  formatShortMonth,
  isMonth,
  maskDate,
  nextDateWithDay,
  pad,
  parseDate,
  today,
} from './dates'

describe('pad', () => {
  it('writes days and months with two digits', () => {
    expect([pad(1), pad(12)]).toEqual(['01', '12'])
  })
})

describe('daysIn', () => {
  it.each([
    ['2026-12', 31],
    ['2027-02', 28],
    ['2028-02', 29],
  ])('%s has %i days', (month, days) => {
    expect(daysIn(month)).toBe(days)
  })
})

describe('nextDateWithDay', () => {
  it.each([
    ['2026-12', 5, '2026-12-05'],
    ['2027-02', 31, '2027-03-31'],
    ['2027-02', 29, '2027-03-29'],
    ['2028-02', 29, '2028-02-29'],
  ])('from %s, day %i is %s', (month, day, date) => {
    expect(nextDateWithDay(month, day)).toBe(date)
  })
})

describe('firstDueDate', () => {
  it.each([
    [5, '2026-12-21', '2027-01-05'],
    [21, '2026-12-21', '2026-12-21'],
    [31, '2027-02-01', '2027-02-28'],
    [31, '2028-02-01', '2028-02-29'],
  ])('day %i starting on %s is first due on %s', (day, start, date) => {
    expect(firstDueDate(day, start)).toBe(date)
  })
})

describe('the local day', () => {
  beforeEach(() => {
    vi.stubEnv('TZ', 'America/Sao_Paulo')
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllEnvs()
  })

  it('is still the previous day after 21:00 in Brazil', () => {
    vi.setSystemTime(new Date('2026-12-18T01:00:00Z'))

    expect(today()).toBe('2026-12-17')
  })

  it('changes at local midnight', () => {
    vi.setSystemTime(new Date('2026-12-18T03:00:00Z'))

    expect(today()).toBe('2026-12-18')
  })

  it('gives the local month, also on the last evening of the month', () => {
    vi.setSystemTime(new Date('2027-01-01T01:00:00Z'))

    expect(currentMonth()).toBe('2026-12')
  })
})

describe('months', () => {
  it('adds and subtracts across years', () => {
    expect(addMonths('2026-12', 1)).toBe('2027-01')
    expect(addMonths('2026-01', -1)).toBe('2025-12')
    expect(addMonths('2026-12', 0)).toBe('2026-12')
  })

  it('recognizes only real months', () => {
    expect(isMonth('2026-12')).toBe(true)
    expect(isMonth('2026-13')).toBe(false)
    expect(isMonth('2026-00')).toBe(false)
    expect(isMonth('2026-1')).toBe(false)
    expect(isMonth('2026-12-05')).toBe(false)
    expect(isMonth('')).toBe(false)
    expect(isMonth(null)).toBe(false)
  })

  it('accepts only the months the API accepts', () => {
    expect(isMonth('2000-01')).toBe(true)
    expect(isMonth('2100-12')).toBe(true)
    expect(isMonth('1999-12')).toBe(false)
    expect(isMonth('2101-01')).toBe(false)
    expect(isMonth('0000-01')).toBe(false)
  })
})

describe('parseDate', () => {
  it.each([
    ['05/12/2026', '2026-12-05'],
    ['5/1/2027', '2027-01-05'],
    [' 29/02/2028 ', '2028-02-29'],
  ])('reads %j as %s', (text, date) => {
    expect(parseDate(text)).toBe(date)
  })

  it.each(['', '05/12', '05/12/26', '29/02/2027', '31/04/2027', '00/01/2027', '12/31/2026', '2026-12-05'])(
    'refuses %j',
    (text) => {
      expect(parseDate(text)).toBeNull()
    },
  )
})

describe('maskDate', () => {
  it.each([
    ['0', '0'],
    ['051', '05/1'],
    ['05122', '05/12/2'],
    ['5/', '05/'],
    ['05/1/', '05/01/'],
    ['051220267', '05/12/2026'],
    ['ab', ''],
  ])('%j becomes %j', (text, masked) => {
    expect(maskDate(text)).toBe(masked)
  })
})

describe('formatting', () => {
  it('writes dates and months in Portuguese', () => {
    expect(formatDate('2026-12-05')).toBe('05/12/2026')
    expect(formatMonth('2026-12')).toBe('dezembro de 2026')
  })

  it('writes a period with or without an end', () => {
    expect(formatPeriod('2026-12-21', null)).toBe('Desde 21/12/2026')
    expect(formatPeriod('2026-12-21', '2027-06-30')).toBe('De 21/12/2026 a 30/06/2027')
  })

  it('writes a short month for the chart axis', () => {
    expect(formatShortMonth('2027-01')).toBe('jan/2027')
    expect(formatShortMonth('2026-12')).toBe('dez/2026')
    expect(formatShortMonth('2026-05')).toBe('mai/2026')
  })
})
