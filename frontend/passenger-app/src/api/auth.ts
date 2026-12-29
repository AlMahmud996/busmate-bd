import { refreshAccessToken, request, setAccessToken } from './client.ts'

export interface SessionUser {
  id: string
  role: string
  full_name: string
}

interface LoginResponse {
  access_token: string
  token_type: string
  expires_in: number
  user: SessionUser
}

export async function login(identifier: string, password: string): Promise<SessionUser> {
  const data = await request<LoginResponse>('/api/v1/auth/login', {
    method: 'POST',
    body: { identifier, password },
  })
  setAccessToken(data.access_token)
  return data.user
}

export interface RegisterInput {
  full_name: string
  phone: string
  email?: string
  password: string
}

/** Creates a passenger account. It does not log in: the caller does that next (UC-2). */
export async function register(input: RegisterInput): Promise<void> {
  await request<unknown>('/api/v1/auth/register', { method: 'POST', body: input })
}

export async function logout(): Promise<void> {
  try {
    await request<void>('/api/v1/auth/logout', { method: 'POST' })
  } finally {
    setAccessToken(null)
  }
}

/** Looks for a session on page load: refresh with the cookie, then read the profile. */
export async function restoreSession(): Promise<SessionUser | null> {
  const token = await refreshAccessToken()
  if (token === null) return null
  const me = await request<SessionUser>('/api/v1/users/me', { auth: true })
  return { id: me.id, role: me.role, full_name: me.full_name }
}
