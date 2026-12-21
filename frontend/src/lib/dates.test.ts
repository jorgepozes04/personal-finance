import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { addMonths, currentMonth, formatDate, formatMonth, formatPeriod, isMonth, today } from './dates'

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

describe('formatting', () => {
  it('writes dates and months in Portuguese', () => {
    expect(formatDate('2026-12-05')).toBe('05/12/2026')
    expect(formatMonth('2026-12')).toBe('dezembro de 2026')
  })

  it('writes a period with or without an end', () => {
    expect(formatPeriod('2026-12-21', null)).toBe('Desde 21/12/2026')
    expect(formatPeriod('2026-12-21', '2027-06-30')).toBe('De 21/12/2026 a 30/06/2027')
  })
})
