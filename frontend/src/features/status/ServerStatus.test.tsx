import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../queryClient'
import { ServerStatus } from './ServerStatus'

function renderWithFetch(fetchStub: () => Promise<Response>) {
  vi.stubGlobal('fetch', vi.fn(fetchStub))
  render(
    <QueryClientProvider client={createQueryClient()}>
      <ServerStatus />
    </QueryClientProvider>,
  )
}

describe('ServerStatus', () => {
  it('tells the user the check is in progress', () => {
    renderWithFetch(() => new Promise(() => {}))

    expect(screen.getByRole('status')).toHaveTextContent('Verificando servidor...')
  })

  it('shows the server as online', async () => {
    renderWithFetch(async () => Response.json({ status: 'UP' }))

    expect(await screen.findByText('Servidor online')).toBeInTheDocument()
  })

  it('shows the server as unavailable when it reports a failure', async () => {
    renderWithFetch(async () => Response.json({ status: 'DOWN' }, { status: 503 }))

    expect(await screen.findByText('Servidor indisponível')).toBeInTheDocument()
  })

  it('shows the server as unavailable when it cannot be reached', async () => {
    renderWithFetch(async () => {
      throw new TypeError('Failed to fetch')
    })

    expect(await screen.findByText('Servidor indisponível')).toBeInTheDocument()
  })
})
