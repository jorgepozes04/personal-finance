import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { StaleVersionNotice } from './StaleVersionNotice'

afterEach(cleanup)

describe('StaleVersionNotice', () => {
  it('announces the message and reloads on request', async () => {
    const onReload = vi.fn()
    render(<StaleVersionNotice message="Mudou em outro lugar." onReload={onReload} />)

    expect(screen.getByRole('alert')).toHaveTextContent('Mudou em outro lugar.')
    expect(onReload).not.toHaveBeenCalled()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    expect(onReload).toHaveBeenCalledTimes(1)
  })

  it('disables the button while reloading', () => {
    render(<StaleVersionNotice message="Mudou." onReload={() => {}} pending />)

    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeDisabled()
  })

  it('announces a failed reload', () => {
    render(<StaleVersionNotice message="Mudou." onReload={() => {}} failure="Não carregou." />)

    expect(screen.getAllByRole('alert').map((alert) => alert.textContent)).toEqual(['Mudou.', 'Não carregou.'])
  })

  // Real browsers drop the focus from a button that becomes disabled, jsdom does not.
  it('gives the focus back to the button after a reload that left it on screen', async () => {
    const notice = (pending: boolean) => <StaleVersionNotice message="Mudou." onReload={() => {}} pending={pending} />
    const { rerender } = render(notice(false))
    const button = screen.getByRole('button', { name: 'Carregar a versão atual' })
    await userEvent.setup().click(button)
    rerender(notice(true))
    button.blur()

    rerender(notice(false))

    expect(button).toHaveFocus()
  })
})
