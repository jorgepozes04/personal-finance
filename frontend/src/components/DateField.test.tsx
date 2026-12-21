import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DateField } from './DateField'

const field = () => screen.getByLabelText<HTMLInputElement>('Vencimento')
const picker = () => document.querySelector<HTMLInputElement>('input[type="date"]')!

function open(date?: string) {
  const onEdit = vi.fn()
  render(<DateField label="Vencimento" name="dueOn" date={date} max="2026-12-31" onEdit={onEdit} />)
  return { user: userEvent.setup(), onEdit }
}

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

describe('DateField', () => {
  it('shows the date as day, month and year, whatever the browser language', () => {
    open('2026-12-05')

    expect(field()).toHaveValue('05/12/2026')
    expect(field()).toHaveAttribute('type', 'text')
    expect(field()).toHaveAttribute('placeholder', 'dd/mm/aaaa')
  })

  it.each(['05122026', '05/12/2026', '5/12/2026'])('adds the slashes while %j is typed', async (typed) => {
    const { user, onEdit } = open()

    await user.type(field(), typed)

    expect(field()).toHaveValue('05/12/2026')
    expect(onEdit).toHaveBeenLastCalledWith('2026-12-05')
  })

  it('reports no date while it is incomplete', async () => {
    const { user, onEdit } = open('2026-12-05')
    await user.click(field())

    await user.keyboard('{Backspace}')

    expect(field()).toHaveValue('05/12/202')
    expect(onEdit).toHaveBeenLastCalledWith('')
  })

  it('erases with backspace through the slashes, down to an empty field', async () => {
    const { user } = open('2026-12-05')
    await user.click(field())

    await user.keyboard('{Backspace>10/}')

    expect(field()).toHaveValue('')
  })

  it('leaves the other parts alone when the day is replaced', async () => {
    const { user, onEdit } = open('2026-12-05')

    await user.type(field(), '17', { initialSelectionStart: 0, initialSelectionEnd: 2 })

    expect(field()).toHaveValue('17/12/2026')
    expect(onEdit).toHaveBeenLastCalledWith('2026-12-17')
  })

  it('opens the calendar on the typed date and takes the chosen one', async () => {
    const showPicker = vi.fn()
    HTMLInputElement.prototype.showPicker = showPicker
    const { user, onEdit } = open('2026-12-05')

    await user.click(screen.getByRole('button', { name: 'Abrir calendário: Vencimento' }))
    expect(showPicker).toHaveBeenCalledOnce()
    expect(picker()).toHaveValue('2026-12-05')
    expect(picker()).toHaveAttribute('max', '2026-12-31')
    fireEvent.change(picker(), { target: { value: '2026-12-17' } })

    expect(field()).toHaveValue('17/12/2026')
    expect(onEdit).toHaveBeenLastCalledWith('2026-12-17')
  })

  it('sends only the text field with the form', () => {
    open('2026-12-05')

    expect(picker()).not.toHaveAttribute('name')
    expect(picker()).toHaveAttribute('tabindex', '-1')
  })
})
