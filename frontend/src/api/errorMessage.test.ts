import { describe, expect, it } from 'vitest'
import { UncertainWriteError } from './client'
import { errorMessage, generalError } from './errorMessage'

const UNCERTAIN = 'Não foi possível confirmar se a alteração foi salva. Confira a lista antes de tentar de novo.'

describe('a write without a response', () => {
  const error = new UncertainWriteError(new TypeError('Failed to fetch'))

  it('asks to check the list before trying again', () => {
    expect(errorMessage(error)).toBe(UNCERTAIN)
  })

  it('is shown as the general error of a form', () => {
    expect(generalError(error, ['description'])).toBe(UNCERTAIN)
  })
})
