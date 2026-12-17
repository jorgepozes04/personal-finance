import { QueryClientProvider, useQuery, type QueryClient } from '@tanstack/react-query'
import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { apiFetch } from './api/client'
import { RequireAuth } from './features/auth/RequireAuth'
import { createQueryClient } from './queryClient'

type Handler = () => Response | Promise<Response>

const ana = { id: '1', name: 'Ana', email: 'ana@example.com' }
const bia = { id: '2', name: 'Bia', email: 'bia@example.com' }
const ok = (body: unknown) => () => Response.json(body)
const status = (code: number) => () => new Response(null, { status: code })
const json = (code: number, body: object) => () => Response.json(body, { status: code })
const networkFailure = () => Promise.reject(new TypeError('Failed to fetch'))
const never = () => new Promise<Response>(() => {})

let queryClient: QueryClient
let routes: Record<string, Handler>
let requests: string[]

function countOf(request: string) {
  return requests.filter((made) => made === request).length
}

// A successful login changes what /me answers, as in the real API.
function logsIn() {
  routes['GET /api/auth/me'] = ok(ana)
  return new Response(null, { status: 204 })
}

function logsOut() {
  routes['GET /api/auth/me'] = status(401)
  return new Response(null, { status: 204 })
}

function deferred() {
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

function renderApp(path = '/') {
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

async function renderLoggedIn() {
  routes['GET /api/auth/me'] = ok(ana)
  const user = renderApp()
  await screen.findByText('Olá, Ana')
  return user
}

type UserEvents = ReturnType<typeof userEvent.setup>

async function submitLogin(user: UserEvents) {
  await user.type(await screen.findByLabelText('E-mail'), 'ana@example.com')
  await user.type(screen.getByLabelText('Senha'), 'senha-secreta')
  await user.click(screen.getByRole('button', { name: 'Entrar' }))
}

async function submitRegistration(user: UserEvents) {
  await user.type(await screen.findByLabelText('Nome'), 'Ana')
  await user.type(screen.getByLabelText('E-mail'), 'ana@example.com')
  await user.type(screen.getByLabelText('Senha'), 'senha-secreta')
  await user.click(screen.getByRole('button', { name: 'Criar conta' }))
}

const loginHeading = () => screen.findByRole('heading', { name: 'Entrar' })

beforeEach(() => {
  // With the cookie present, writes do not make an extra GET /api/auth/me.
  document.cookie = 'XSRF-TOKEN=test; path=/'
  queryClient = createQueryClient()
  requests = []
  routes = {
    'GET /api/auth/me': status(401),
    'GET /actuator/health': ok({ status: 'UP' }),
  }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const request = `${init?.method ?? 'GET'} ${path}`
    requests.push(request)
    const handler = routes[request]
    if (!handler) throw new Error(`Unexpected request: ${request}`)
    return handler()
  })
})

afterEach(() => {
  cleanup()
  queryClient.clear()
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
})

describe('session check', () => {
  it('sends an anonymous visitor to the login screen', async () => {
    renderApp()

    expect(await loginHeading()).toBeInTheDocument()
  })

  it('shows progress, not the login form, while the session is unknown', () => {
    routes['GET /api/auth/me'] = never
    renderApp()

    expect(screen.getByText('Carregando...')).toBeInTheDocument()
    expect(screen.queryByLabelText('E-mail')).not.toBeInTheDocument()
  })

  it.each([
    ['answers 500', '/', status(500)],
    ['cannot be reached', '/', networkFailure],
    ['answers 500 on the login route', '/entrar', status(500)],
  ])('offers to try again when the API %s', async (_, path, failure) => {
    routes['GET /api/auth/me'] = failure
    const user = renderApp(path)

    expect(await screen.findByText('Não foi possível conectar ao servidor.')).toBeInTheDocument()
    expect(screen.queryByLabelText('E-mail')).not.toBeInTheDocument()

    routes['GET /api/auth/me'] = ok(ana)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Olá, Ana')).toBeInTheDocument()
  })

  it.each(['/entrar', '/cadastro'])('sends a logged-in user from %s to the home page', async (path) => {
    routes['GET /api/auth/me'] = ok(ana)
    renderApp(path)

    expect(await screen.findByText('Olá, Ana')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent(/^\/$/)
  })
})

describe('login', () => {
  it('opens the app', async () => {
    routes['POST /api/auth/login'] = logsIn
    const user = renderApp('/entrar')

    await submitLogin(user)

    expect(await screen.findByText('Olá, Ana')).toBeInTheDocument()
  })

  it('returns to the requested location, even through the registration link', async () => {
    routes['POST /api/auth/login'] = logsIn
    const user = renderApp('/?mes=2026-12')

    await user.click(await screen.findByRole('link', { name: 'Criar conta' }))
    await user.click(await screen.findByRole('link', { name: 'Entrar' }))
    await submitLogin(user)

    await screen.findByText('Olá, Ana')
    expect(screen.getByTestId('location')).toHaveTextContent('/?mes=2026-12')
  })

  it('explains a wrong password, keeps the email and leaves the cache alone', async () => {
    routes['POST /api/auth/login'] = status(401)
    queryClient.setQueryData(['probe'], 'public')
    const user = renderApp('/entrar')

    await submitLogin(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha incorretos.')
    expect(screen.getByLabelText('E-mail')).toHaveValue('ana@example.com')
    expect(queryClient.getQueryData(['probe'])).toBe('public')
  })

  it('reports a network failure', async () => {
    routes['POST /api/auth/login'] = networkFailure
    const user = renderApp('/entrar')

    await submitLogin(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
  })

  it('reports a failure to load the session after the password is accepted', async () => {
    routes['POST /api/auth/login'] = () => {
      routes['GET /api/auth/me'] = status(500)
      return new Response(null, { status: 204 })
    }
    const user = renderApp('/entrar')

    await submitLogin(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
  })

  it('sends one request on a double click', async () => {
    const answer = deferred()
    routes['POST /api/auth/login'] = () => answer.promise
    const user = renderApp('/entrar')
    await user.type(await screen.findByLabelText('E-mail'), 'ana@example.com')
    await user.type(screen.getByLabelText('Senha'), 'senha-secreta')

    await user.dblClick(screen.getByRole('button', { name: 'Entrar' }))

    expect(screen.getByRole('button', { name: 'Entrar' })).toBeDisabled()
    answer.resolve(logsIn())
    await screen.findByText('Olá, Ana')
    expect(countOf('POST /api/auth/login')).toBe(1)
  })
})

describe('registration', () => {
  it('creates the account, logs in and opens the app', async () => {
    routes['POST /api/auth/register'] = json(201, ana)
    routes['POST /api/auth/login'] = logsIn
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByText('Olá, Ana')).toBeInTheDocument()
    expect(requests.filter((request) => request.startsWith('POST'))).toEqual([
      'POST /api/auth/register',
      'POST /api/auth/login',
    ])
  })

  it('asks the user to log in when the automatic login fails', async () => {
    routes['POST /api/auth/register'] = json(201, ana)
    routes['POST /api/auth/login'] = networkFailure
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByText('Conta criada. Entre para continuar.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/entrar')
  })

  it('links each field message to its input', async () => {
    routes['POST /api/auth/register'] = json(400, {
      errors: { email: 'Informe um e-mail válido.', password: 'Senha muito curta.' },
    })
    const user = renderApp('/cadastro')
    expect(await screen.findByLabelText('Senha')).toHaveAccessibleDescription('Mínimo de 8 caracteres')

    await submitRegistration(user)

    expect(await screen.findByText('Informe um e-mail válido.')).toBeInTheDocument()
    const email = screen.getByLabelText('E-mail')
    expect(email).toHaveAttribute('aria-invalid', 'true')
    expect(email).toHaveAccessibleDescription('Informe um e-mail válido.')
    expect(screen.getByLabelText('Senha')).toHaveAccessibleDescription(
      'Mínimo de 8 caracteres Senha muito curta.',
    )
    expect(screen.getByLabelText('Nome')).not.toHaveAttribute('aria-invalid', 'true')
  })

  it('shows that the email is already in use', async () => {
    routes['POST /api/auth/register'] = json(409, { detail: 'Já existe uma conta com este e-mail.' })
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conta com este e-mail.')
  })
})

describe('end of session', () => {
  it('logs out and forgets cached data', async () => {
    routes['POST /api/auth/logout'] = logsOut
    const user = await renderLoggedIn()
    queryClient.setQueryData(['probe'], 'private')

    await user.click(screen.getByRole('button', { name: 'Sair' }))

    expect(await loginHeading()).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
  })

  it('ignores responses to requests made before logout', async () => {
    routes['POST /api/auth/logout'] = logsOut
    const user = await renderLoggedIn()
    const oldSession = deferred()
    const oldProbe = deferred()
    routes['GET /api/auth/me'] = () => oldSession.promise
    routes['GET /api/probe'] = () => oldProbe.promise
    void queryClient.invalidateQueries({ queryKey: ['session'] })
    queryClient
      .fetchQuery({ queryKey: ['probe'], queryFn: () => apiFetch('/api/probe') })
      .catch(() => {})
    await waitFor(() => expect(requests).toContain('GET /api/probe'))

    await user.click(screen.getByRole('button', { name: 'Sair' }))
    await loginHeading()
    // A later refetch would hide a restored user, so every cached value is recorded.
    const sessions: unknown[] = []
    const stopRecording = queryClient
      .getQueryCache()
      .subscribe(() => sessions.push(queryClient.getQueryData(['session'])))
    await act(async () => {
      oldSession.resolve(Response.json(ana))
      oldProbe.resolve(Response.json('private'))
      await new Promise((resolve) => setTimeout(resolve, 20))
    })
    stopRecording()

    expect(sessions).not.toContainEqual(ana)
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(queryClient.getQueryData(['session'])).toBeNull()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
  })

  it('keeps the user logged in when logout fails', async () => {
    routes['POST /api/auth/logout'] = status(500)
    const user = await renderLoggedIn()

    await user.click(screen.getByRole('button', { name: 'Sair' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível sair. Tente novamente.')
    expect(screen.getByText('Olá, Ana')).toBeInTheDocument()
  })

  it('goes to login when logout finds the session already expired', async () => {
    const user = await renderLoggedIn()
    queryClient.setQueryData(['probe'], 'private')
    routes['GET /api/auth/me'] = status(401)
    routes['POST /api/auth/logout'] = status(401)

    await user.click(screen.getByRole('button', { name: 'Sair' }))

    expect(await loginHeading()).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
  })

  it('goes to login and forgets cached data when a query fails with 401', async () => {
    await renderLoggedIn()
    queryClient.setQueryData(['probe'], 'private')
    routes['GET /api/auth/me'] = status(401)
    routes['GET /api/expired'] = status(401)

    await act(() =>
      queryClient.prefetchQuery({ queryKey: ['expired'], queryFn: () => apiFetch('/api/expired') }),
    )

    expect(await loginHeading()).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
    expect(countOf('GET /api/expired')).toBe(1)
  })

  it('forgets cached data when the session check itself finds the session expired', async () => {
    await renderLoggedIn()
    queryClient.setQueryData(['probe'], 'private')
    routes['GET /api/auth/me'] = status(401)

    await act(() => queryClient.invalidateQueries({ queryKey: ['session'] }))

    expect(await loginHeading()).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
  })
})

describe('explicit logout', () => {
  it.each([
    ['succeeds', 204],
    ['finds the session already expired', 401],
  ])('does not pass the page on to the next person when it %s', async (_, code) => {
    routes['GET /api/auth/me'] = ok(ana)
    routes['POST /api/auth/logout'] = () => {
      logsOut()
      return new Response(null, { status: code })
    }
    routes['POST /api/auth/login'] = () => {
      routes['GET /api/auth/me'] = ok(bia)
      return new Response(null, { status: 204 })
    }
    const user = renderApp('/?mes=2026-12')
    await screen.findByText('Olá, Ana')

    await user.click(screen.getByRole('button', { name: 'Sair' }))
    await submitLogin(user)

    await screen.findByText('Olá, Bia')
    expect(screen.getByTestId('location')).toHaveTextContent(/^\/$/)
  })

  it('still returns to the page when the session expires after a failed logout', async () => {
    routes['GET /api/auth/me'] = ok(ana)
    routes['POST /api/auth/logout'] = status(500)
    routes['POST /api/auth/login'] = logsIn
    const user = renderApp('/?mes=2026-12')
    await screen.findByText('Olá, Ana')
    await user.click(screen.getByRole('button', { name: 'Sair' }))
    await screen.findByRole('alert')

    routes['GET /api/auth/me'] = status(401)
    await act(() => queryClient.invalidateQueries({ queryKey: ['session'] }))
    await submitLogin(user)

    await screen.findByText('Olá, Ana')
    expect(screen.getByTestId('location')).toHaveTextContent('/?mes=2026-12')
  })
})

describe('switch to another user in another tab', () => {
  function PrivateNote() {
    const { data } = useQuery({
      queryKey: ['probe'],
      queryFn: () => apiFetch<string>('/api/probe'),
      staleTime: Infinity,
    })
    return <p>{data ?? 'Sem dados'}</p>
  }

  function renderPrivateNote() {
    routes['GET /api/auth/me'] = ok(ana)
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <Routes>
            <Route element={<RequireAuth />}>
              <Route path="/" element={<PrivateNote />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }

  async function switchToBia() {
    routes['GET /api/auth/me'] = ok(bia)
    await act(() => queryClient.invalidateQueries({ queryKey: ['session'] }))
  }

  it('forgets cached data', async () => {
    await renderLoggedIn()
    queryClient.setQueryData(['probe'], 'private')

    await switchToBia()

    expect(await screen.findByText('Olá, Bia')).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBeUndefined()
  })

  it('stops showing data on a mounted screen', async () => {
    routes['GET /api/probe'] = ok('Nota da Ana')
    renderPrivateNote()
    await screen.findByText('Nota da Ana')

    routes['GET /api/probe'] = never
    await switchToBia()

    expect(await screen.findByText('Sem dados')).toBeInTheDocument()
    expect(screen.queryByText('Nota da Ana')).not.toBeInTheDocument()
  })

  it('ignores a response to a request made for the previous user', async () => {
    const oldProbe = deferred()
    routes['GET /api/probe'] = () => oldProbe.promise
    renderPrivateNote()
    await waitFor(() => expect(requests).toContain('GET /api/probe'))

    routes['GET /api/probe'] = ok('Nota da Bia')
    await switchToBia()
    await act(async () => {
      oldProbe.resolve(Response.json('Nota da Ana'))
      await new Promise((resolve) => setTimeout(resolve, 20))
    })

    expect(screen.getByText('Nota da Bia')).toBeInTheDocument()
    expect(queryClient.getQueryData(['probe'])).toBe('Nota da Bia')
  })

  it('keeps mounted screens alive when an outdated session check answers 401', async () => {
    routes['GET /api/probe'] = never
    renderPrivateNote()
    await waitFor(() => expect(requests).toContain('GET /api/probe'))
    const oldSession = deferred()
    routes['GET /api/auth/me'] = () => oldSession.promise
    void queryClient.invalidateQueries({ queryKey: ['session'] })
    await waitFor(() => expect(countOf('GET /api/auth/me')).toBe(2))

    routes['GET /api/auth/me'] = ok(ana)
    await act(() => queryClient.invalidateQueries({ queryKey: ['session'] }))
    await act(async () => {
      oldSession.resolve(new Response(null, { status: 401 }))
      await new Promise((resolve) => setTimeout(resolve, 20))
    })

    expect(queryClient.getQueryData(['session'])).toEqual(ana)
    expect(queryClient.getQueryCache().find({ queryKey: ['probe'] })?.getObserversCount()).toBe(1)
  })
})

describe('errors', () => {
  it('shows a page for unknown routes', async () => {
    renderApp('/nao-existe')

    expect(screen.getByRole('heading', { name: 'Página não encontrada' })).toBeInTheDocument()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/')
  })
})
