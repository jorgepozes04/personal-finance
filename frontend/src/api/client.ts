const TIMEOUT_MS = 10_000
const XSRF_COOKIE = 'XSRF-TOKEN'
const XSRF_HEADER = 'X-XSRF-TOKEN'
const SAFE_METHODS = ['GET', 'HEAD', 'OPTIONS']

export class ApiError extends Error {
  status: number
  detail?: string
  fieldErrors: Record<string, string>
  code?: string

  constructor(status: number, detail?: string, fieldErrors: Record<string, string> = {}, code?: string) {
    super(detail ?? `Request failed with status ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.detail = detail
    this.fieldErrors = fieldErrors
    this.code = code
  }
}

// The write was sent and no response came back, so it may or may not have been saved.
export class UncertainWriteError extends Error {
  constructor(cause: unknown) {
    super('No response to a write request', { cause })
    this.name = 'UncertainWriteError'
  }
}

export function isUncertainWrite(error: unknown): boolean {
  return error instanceof UncertainWriteError
}

export function isNotFound(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404
}

// The record was saved elsewhere after the form loaded it.
export function isStaleVersion(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409 && error.code === 'STALE_VERSION'
}

function readXsrfToken(): string | undefined {
  for (const cookie of document.cookie.split(';')) {
    const [name, ...value] = cookie.trim().split('=')
    if (name === XSRF_COOKIE) return decodeURIComponent(value.join('='))
  }
  return undefined
}

// Any response from /api/auth/me, even 401, makes the backend set the XSRF cookie.
async function ensureXsrfToken(): Promise<string | undefined> {
  const existing = readXsrfToken()
  if (existing) return existing
  await fetch('/api/auth/me', { signal: AbortSignal.timeout(TIMEOUT_MS) })
  return readXsrfToken()
}

type Parsed = { empty: true } | { empty: false; valid: boolean; value?: unknown }

async function parseBody(response: Response): Promise<Parsed> {
  const text = await response.text()
  if (!text) return { empty: true }
  try {
    return { empty: false, valid: true, value: JSON.parse(text) }
  } catch {
    return { empty: false, valid: false }
  }
}

function toApiError(status: number, body: unknown): ApiError {
  const problem = typeof body === 'object' && body !== null ? (body as Record<string, unknown>) : {}
  const detail = typeof problem.detail === 'string' ? problem.detail : undefined
  const fieldErrors: Record<string, string> = {}
  if (typeof problem.errors === 'object' && problem.errors !== null) {
    for (const [field, message] of Object.entries(problem.errors)) {
      if (typeof message === 'string') fieldErrors[field] = message
    }
  }
  const code = typeof problem.code === 'string' ? problem.code : undefined
  return new ApiError(status, detail, fieldErrors, code)
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')

  const method = (init.method ?? 'GET').toUpperCase()
  const writes = !SAFE_METHODS.includes(method)
  if (writes) {
    const token = await ensureXsrfToken()
    if (token) headers.set(XSRF_HEADER, token)
  }

  const timeout = AbortSignal.timeout(TIMEOUT_MS)
  const signal = init.signal ? AbortSignal.any([init.signal, timeout]) : timeout

  let response: Response
  try {
    response = await fetch(path, { ...init, headers, signal })
  } catch (error) {
    // A network failure or the timeout. A request the caller cancelled is not one of them.
    const unanswered =
      error instanceof TypeError || (error instanceof DOMException && error.name === 'TimeoutError')
    if (writes && unanswered && !init.signal?.aborted) throw new UncertainWriteError(error)
    throw error
  }
  const parsed = await parseBody(response)
  const body = parsed.empty || !parsed.valid ? undefined : parsed.value
  if (!response.ok) throw toApiError(response.status, body)
  if (!parsed.empty && !parsed.valid) throw new ApiError(response.status)
  return body as T
}
