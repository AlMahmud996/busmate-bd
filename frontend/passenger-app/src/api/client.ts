const API_URL: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8081'

export interface FieldProblem {
  field: string
  message: string
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly correlationId: string | null
  readonly fields: FieldProblem[]

  constructor(status: number, code: string, message: string, correlationId: string | null, fields: FieldProblem[]) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.correlationId = correlationId
    this.fields = fields
  }
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH'
  body?: unknown
  auth?: boolean
}

interface RefreshResponse {
  access_token: string
  expires_in: number
}

// The access token lives only in this variable. It is never written to storage.
let accessToken: string | null = null
let refreshInFlight: Promise<string | null> | null = null

export function setAccessToken(token: string | null): void {
  accessToken = token
}

function readText(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

async function toApiError(response: Response): Promise<ApiError> {
  const body: unknown = await response.json().catch(() => null)
  const problem = typeof body === 'object' && body !== null ? (body as Record<string, unknown>) : {}
  const fields: FieldProblem[] = []
  if (Array.isArray(problem.errors)) {
    for (const item of problem.errors) {
      if (typeof item === 'object' && item !== null) {
        const entry = item as Record<string, unknown>
        fields.push({ field: readText(entry.field), message: readText(entry.message) })
      }
    }
  }
  return new ApiError(
    response.status,
    readText(problem.code) || 'UNKNOWN',
    readText(problem.detail) || readText(problem.title) || 'The request failed',
    readText(problem.correlation_id) || null,
    fields,
  )
}

async function send<T>(path: string, options: RequestOptions, token: string | null): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (token !== null) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(API_URL + path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: 'include',
    })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'The server cannot be reached', null, [])
  }
  if (!response.ok) throw await toApiError(response)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

async function requestRefresh(): Promise<string | null> {
  try {
    const data = await send<RefreshResponse>('/api/v1/auth/refresh', { method: 'POST' }, null)
    accessToken = data.access_token
    return accessToken
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      accessToken = null
      return null
    }
    throw error
  }
}

/**
 * Asks for a new access token with the refresh cookie. Callers that arrive while
 * a refresh is running share it, because the cookie rotates and a second request
 * with the old value would count as theft (ADR 0002). Resolves to null when the
 * server says there is no valid session.
 */
export function refreshAccessToken(): Promise<string | null> {
  refreshInFlight ??= requestRefresh().finally(() => {
    refreshInFlight = null
  })
  return refreshInFlight
}

/** One call to the API. With auth: true it sends the token, and after a 401 it refreshes once and retries. */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  if (options.auth !== true) return send<T>(path, options, null)
  try {
    return await send<T>(path, options, accessToken)
  } catch (error) {
    // A wrong password is also a 401, but a new token cannot fix it, so it is not retried.
    if (!(error instanceof ApiError) || error.status !== 401 || error.code === 'INVALID_CREDENTIALS') throw error
    const fresh = await refreshAccessToken()
    if (fresh === null) throw error
    return send<T>(path, options, fresh)
  }
}

export function describeError(error: unknown): string {
  if (!(error instanceof ApiError)) return 'Something went wrong. Try again.'
  switch (error.code) {
    case 'NETWORK_ERROR':
      return 'Cannot reach the server. Check the connection and try again.'
    case 'RATE_LIMITED':
      return 'Too many attempts. Wait a moment and try again.'
    case 'DEPENDENCY_UNAVAILABLE':
      return 'The service is not available right now. Try again later.'
    default:
      return error.correlationId === null
        ? 'Something went wrong. Try again.'
        : `Something went wrong. Try again. Reference: ${error.correlationId}`
  }
}
