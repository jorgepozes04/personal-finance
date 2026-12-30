import { QueryClientProvider, type QueryClient } from '@tanstack/react-query'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, beforeEach, vi } from 'vitest'
import App from '../App'
import { createQueryClient } from '../queryClient'

// The body is the parsed JSON the app sent, or undefined when it sent none.
export type Handler = (body: unknown) => Response | Promise<Response>

export const ana = { id: '1', name: 'Ana', email: 'ana@example.com' }
export const bia = { id: '2', name: 'Bia', email: 'bia@example.com' }
export const ok = (body: unknown) => () => Response.json(body)
export const status = (code: number) => () => new Response(null, { status: code })
export const json = (code: number, body: object) => () => Response.json(body, { status: code })
export const networkFailure = () => Promise.reject(new TypeError('Failed to fetch'))
export const never = () => new Promise<Response>(() => {})
export const STALE_MESSAGE =
  'Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.'
export const staleVersion = json(409, { code: 'STALE_VERSION', detail: STALE_MESSAGE })

export let queryClient: QueryClient
// Keyed by method and path with the query string, as in 'GET /api/transactions?month=2026-12'.
export let routes: Record<string, Handler>
// Every request made, in the same format as the route keys.
export let requests: string[]
// The JSON bodies sent, by request.
export let bodies: { request: string; body: unknown }[]

export function countOf(request: string) {
  return requests.filter((made) => made === request).length
}

export function bodiesOf(request: string) {
  return bodies.filter((sent) => sent.request === request).map((sent) => sent.body)
}

// A successful login changes what /me answers, as in the real API.
export function logsIn() {
  routes['GET /api/auth/me'] = ok(ana)
  return new Response(null, { status: 204 })
}

export function logsOut() {
  routes['GET /api/auth/me'] = status(401)
  return new Response(null, { status: 204 })
}

export function deferred() {
  let resolve!: (response: Response) => void
  const promise = new Promise<Response>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

function CurrentLocation() {
  const { pathname, search } = useLocation()
  return <output data-testid="location">{pathname + search}</output>
}

export function renderApp(path = '/') {
  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <App />
        <CurrentLocation />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return userEvent.setup()
}

export async function renderLoggedIn(path = '/') {
  routes['GET /api/auth/me'] = ok(ana)
  const user = renderApp(path)
  await screen.findByRole('link', { name: 'Início' })
  return user
}

export type UserEvents = ReturnType<typeof userEvent.setup>

function readJson(init?: RequestInit): unknown {
  if (typeof init?.body !== 'string') return undefined
  try {
    return JSON.parse(init.body)
  } catch {
    return undefined
  }
}

beforeEach(() => {
  // With the cookie present, writes do not make an extra GET /api/auth/me.
  document.cookie = 'XSRF-TOKEN=test; path=/'
  queryClient = createQueryClient()
  requests = []
  bodies = []
  routes = {
    'GET /api/auth/me': status(401),
    'GET /actuator/health': ok({ status: 'UP' }),
  }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const request = `${init?.method ?? 'GET'} ${path}`
    requests.push(request)
    const body = readJson(init)
    if (body !== undefined) bodies.push({ request, body })
    const handler = routes[request]
    if (!handler) throw new Error(`Unexpected request: ${request}`)
    return handler(body)
  })
})

afterEach(() => {
  cleanup()
  queryClient.clear()
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
})
