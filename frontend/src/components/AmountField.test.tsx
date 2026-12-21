import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AmountField } from './AmountField'

const field = () => screen.getByLabelText<HTMLInputElement>('Valor')

function open(amount?: string) {
  const onEdit = vi.fn()
  render(<AmountField label="Valor" name="amount" amount={amount} onEdit={onEdit} />)
  return { user: userEvent.setup(), onEdit }
}

const paste = (text: string) => fireEvent.paste(field(), { clipboardData: { getData: () => text } })

afterEach(cleanup)

describe('AmountField', () => {
  it('formats while the digits are typed', async () => {
    const { user, onEdit } = open()
    const seen: string[] = []

    for (const digit of '123456') {
      await user.type(field(), digit)
      seen.push(field().value)
    }

    expect(seen).toEqual(['0,01', '0,12', '1,23', '12,34', '123,45', '1.234,56'])
    expect(onEdit).toHaveBeenCalledTimes(6)
  })

  it('gives the same amount when the separators are typed too', async () => {
    const { user } = open()

    await user.type(field(), '1.234,56')

    expect(field()).toHaveValue('1.234,56')
  })

  it('removes the last digit with backspace, down to an empty field', async () => {
    const { user } = open('12.34')
    await user.click(field())

    await user.keyboard('{Backspace}')
    expect(field()).toHaveValue('1,23')
    await user.keyboard('{Backspace}{Backspace}{Backspace}')

    expect(field()).toHaveValue('')
  })

  it('keeps the cursor in place when a digit in the middle changes', () => {
    open('1234.56')

    // "9" typed after "1.2": the browser reports the text and the cursor before the mask.
    field().focus()
    fireEvent.input(field(), { target: { value: '1.2934,56', selectionStart: 4, selectionEnd: 4 } })

    expect(field()).toHaveValue('12.934,56')
    expect(field().selectionStart).toBe(4)
  })

  it('leaves the cursor next to the typed digit, so that backspace removes it', () => {
    open('1234.56')
    field().focus()

    fireEvent.input(field(), { target: { value: '19.234,56', selectionStart: 2, selectionEnd: 2 } })

    expect(field()).toHaveValue('19.234,56')
    expect(field().selectionStart).toBe(2)
  })

  it('passes the separator when deleting forward', () => {
    open('19234.56')
    field().focus()

    fireEvent.input(field(), {
      target: { value: '19234,56', selectionStart: 2, selectionEnd: 2 },
      inputType: 'deleteContentForward',
    })

    expect(field()).toHaveValue('19.234,56')
    expect(field().selectionStart).toBe(3)
  })

  it.each([
    ['1500', '1.500,00'],
    ['R$ 1.234,5', '1.234,50'],
    ['12.50', '12,50'],
  ])('reads a pasted %j as a whole amount', (text, shown) => {
    const { onEdit } = open('99.00')

    paste(text)

    expect(field()).toHaveValue(shown)
    expect(onEdit).toHaveBeenCalledOnce()
  })

  it.each(['12,345', 'abc', '12345678901'])('ignores a pasted %j instead of reinterpreting it', (text) => {
    open('99.00')

    paste(text)

    expect(field()).toHaveValue('99,00')
  })
})
