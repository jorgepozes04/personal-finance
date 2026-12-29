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
})
