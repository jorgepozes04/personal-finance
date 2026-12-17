import { render, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { ErrorBoundary } from './ErrorBoundary'

function Broken(): never {
  throw new Error('broken screen')
}

it('replaces a broken screen with the error page', () => {
  render(
    <ErrorBoundary>
      <Broken />
    </ErrorBoundary>,
    { onCaughtError: () => {} },
  )

  expect(screen.getByText('Algo deu errado.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
})
