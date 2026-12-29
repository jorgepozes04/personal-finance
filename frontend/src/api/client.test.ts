import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, UncertainWriteError, apiFetch } from './client'
import { fetchMe, login } from './auth'

function clearCookies() {
  for (const cookie of document.cookie.split(';')) {
    const name = cookie.split('=')[0].trim()
    if (name) document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`
  }
}

function headersOf(call: unknown[]): Headers {
  return new Headers((call[1] as RequestInit | undefined)?.headers)
}

describe('apiFetch', () => {
  beforeEach(clearCookies)
  afterEach(clearCookies)

  it('does not send the XSRF header on GET', async () => {
    document.cookie = 'XSRF-TOKEN=abc; path=/'
    const fetchMock = vi.fn().mockResolvedValue(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await apiFetch('/api/auth/me')

    expect(headersOf(fetchMock.mock.calls[0]).has('X-XSRF-TOKEN')).toBe(false)
  })

  it('sends the XSRF cookie value on POST', async () => {
    document.cookie = 'XSRF-TOKEN=abc; path=/'
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', fetchMock)

    await apiFetch('/api/auth/logout', { method: 'POST' })

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(headersOf(fetchMock.mock.calls[0]).get('X-XSRF-TOKEN')).toBe('abc')
  })

  it('fetches /api/auth/me first when the cookie is missing, even if it answers 401', async () => {
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/auth/me') {
        document.cookie = 'XSRF-TOKEN=fresh; path=/'
        return new Response(null, { status: 401 })
      }
      return new Response(null, { status: 204 })
    })
    vi.stubGlobal('fetch', fetchMock)

    await apiFetch('/api/auth/logout', { method: 'POST' })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/me')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/auth/logout')
    expect(headersOf(fetchMock.mock.calls[1]).get('X-XSRF-TOKEN')).toBe('fresh')
  })

  it('throws ApiError with field errors on 400', async () => {
    const body = JSON.stringify({ errors: { email: 'Informe um e-mail válido.' } })
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(body, { status: 400, headers: { 'Content-Type': 'application/problem+json' } }),
      ),
    )

    const error = await apiFetch('/api/auth/register').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(400)
    expect((error as ApiError).fieldErrors.email).toBe('Informe um e-mail válido.')
  })

  it('throws ApiError with empty fieldErrors when the error body is not JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('<html>Bad Gateway</html>', { status: 502 })))

    const error = await apiFetch('/api/auth/me').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(502)
    expect((error as ApiError).fieldErrors).toEqual({})
  })

  it('exposes the detail of a problem response', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response(JSON.stringify({ detail: 'E-mail já cadastrado.' }), { status: 409 })),
    )

    const error = await apiFetch('/api/auth/me').catch((e: unknown) => e)

    expect((error as ApiError).detail).toBe('E-mail já cadastrado.')
  })

  it('rejects with ApiError when a 200 body is not valid JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('<html>spa</html>', { status: 200 })))

    const error = await apiFetch('/api/auth/me').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(200)
    expect((error as ApiError).detail).toBeUndefined()
    expect((error as ApiError).fieldErrors).toEqual({})
  })

  it('resolves to undefined on a 200 with an empty body', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 200 })))

    await expect(apiFetch('/api/auth/me')).resolves.toBeUndefined()
  })

  it('resolves to undefined on 204', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })))

    await expect(apiFetch('/api/auth/me')).resolves.toBeUndefined()
  })
})

describe('a request without a response', () => {
  beforeEach(() => {
    clearCookies()
    document.cookie = 'XSRF-TOKEN=abc; path=/'
  })
  afterEach(clearCookies)

  it.each([
    ['POST', new TypeError('Failed to fetch')],
    ['PUT', new DOMException('The operation timed out.', 'TimeoutError')],
    ['DELETE', new TypeError('Failed to fetch')],
  ])('writeWithoutResponseIsUncertain: %s', async (method, failure) => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(failure))

    const error = await apiFetch('/api/transactions', { method }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(UncertainWriteError)
    expect((error as UncertainWriteError).name).toBe('UncertainWriteError')
    expect((error as UncertainWriteError).cause).toBe(failure)
  })

  it('readWithoutResponseIsNotUncertain', async () => {
    const failure = new TypeError('Failed to fetch')
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(failure))

    await expect(apiFetch('/api/transactions')).rejects.toBe(failure)
  })

  it('keeps the error of a write the caller cancelled', async () => {
    const controller = new AbortController()
    controller.abort()
    const failure = new DOMException('Aborted', 'AbortError')
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(failure))

    await expect(apiFetch('/api/transactions', { method: 'POST', signal: controller.signal })).rejects.toBe(failure)
  })

  it('keeps the error when the write was never sent', async () => {
    clearCookies()
    const failure = new TypeError('Failed to fetch')
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(failure))

    await expect(apiFetch('/api/transactions', { method: 'POST' })).rejects.toBe(failure)
  })
})

describe('fetchMe', () => {
  it('returns null on 401', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 401 })))

    await expect(fetchMe()).resolves.toBeNull()
  })

  it('rejects on 500', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 500 })))

    await expect(fetchMe()).rejects.toBeInstanceOf(ApiError)
  })
})

describe('login', () => {
  beforeEach(clearCookies)
  afterEach(clearCookies)

  it('posts the credentials as a form, encoding special characters', async () => {
    document.cookie = 'XSRF-TOKEN=abc; path=/'
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', fetchMock)

    await login({ email: 'ana@example.com', password: 'a&b=c+d é' })

    const [path, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(path).toBe('/api/auth/login')
    expect(init.method).toBe('POST')
    expect(init.body).toBeInstanceOf(URLSearchParams)
    const body = init.body as URLSearchParams
    expect(body.get('email')).toBe('ana@example.com')
    expect(body.get('password')).toBe('a&b=c+d é')
    expect(body.toString()).toBe('email=ana%40example.com&password=a%26b%3Dc%2Bd+%C3%A9')
  })
})
