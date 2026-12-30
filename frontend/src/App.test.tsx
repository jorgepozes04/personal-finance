import { QueryClientProvider, useQuery } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it } from 'vitest'
import { apiFetch } from './api/client'
import { RequireAuth } from './features/auth/RequireAuth'
// The home page loads the chart on demand. Loaded up front so that no test pays for, or waits on, Recharts' first import.
// Here and not in the setup file: a module loaded there can no longer be mocked, and HomePageChartLoad mocks this one.
import './features/home/EvolutionChart'
import { currentMonth } from './lib/dates'
import {
  ana,
  bia,
  countOf,
  deferred,
  json,
  logsIn,
  logsOut,
  networkFailure,
  never,
  ok,
  queryClient,
  renderApp,
  renderLoggedIn,
  requests,
  routes,
  status,
  type UserEvents,
} from './test/renderApp'


// The home page shows the dashboard: answers for the month the page opens on, and for the one
// in the address of these tests.
beforeEach(() => {
  const empty = { expected: '0.00', realized: '0.00' }
  for (const month of [currentMonth(), '2026-12']) {
    routes[`GET /api/dashboard/summary?month=${month}`] = ok({ month, income: empty, expense: empty, result: empty })
    routes[`GET /api/dashboard/evolution?month=${month}`] = ok([])
    routes[`GET /api/dashboard/categories?month=${month}`] = ok([])
  }
  routes['GET /api/dashboard/agenda'] = ok({ overdue: [], upcoming: [], committed: '0.00' })
})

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

  it('shows the message when login is throttled', async () => {
    const detail = 'Muitas tentativas de entrar com este e-mail. Aguarde alguns minutos e tente de novo.'
    routes['POST /api/auth/login'] = json(429, { status: 429, detail })
    const user = renderApp('/entrar')

    await submitLogin(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(detail)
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

  it('focuses the first invalid field', async () => {
    routes['POST /api/auth/register'] = json(400, {
      errors: { email: 'Informe um e-mail válido.', password: 'Senha muito curta.' },
    })
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    await screen.findByText('Informe um e-mail válido.')
    expect(screen.getByLabelText('E-mail')).toHaveFocus()
  })

  it('shows a general error when the API reports a field the form does not have', async () => {
    routes['POST /api/auth/register'] = json(400, { errors: { terms: 'Aceite os termos.' } })
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Aceite os termos.')
  })

  it('shows that the email is already in use', async () => {
    routes['POST /api/auth/register'] = json(409, { detail: 'Já existe uma conta com este e-mail.' })
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conta com este e-mail.')
  })

  it('shows the message when registrations are throttled', async () => {
    const detail = 'Muitos cadastros feitos desta rede. Tente de novo mais tarde.'
    routes['POST /api/auth/register'] = json(429, { status: 429, detail })
    const user = renderApp('/cadastro')

    await submitRegistration(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(detail)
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

    // The old screen may show the new name for a moment before the key change replaces it, so
    // wait for the final screen instead of holding on to the first element found.
    await waitFor(() => expect(screen.getByText('Olá, Bia')).toBeInTheDocument())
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
