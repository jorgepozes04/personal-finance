import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { LoadError } from './LoadError'

afterEach(cleanup)

describe('LoadError', () => {
  it('announces the failure and tries again', async () => {
    const retry = vi.fn()
    render(<LoadError message="Não carregou." onRetry={retry} />)

    expect(screen.getByRole('alert').textContent).toBe('Não carregou.')
    await userEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }))
    expect(retry).toHaveBeenCalledOnce()
  })

  it('offers only the way out it is given when there is nothing to try again', () => {
    render(
      <LoadError message="Não existe.">
        <a href="/">Voltar</a>
      </LoadError>,
    )

    expect(screen.queryByRole('button')).toBeNull()
    expect(screen.getByRole('link', { name: 'Voltar' })).toBeDefined()
  })
})
