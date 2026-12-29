import { useCallback, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { login as apiLogin, logout as apiLogout, restoreSession } from '../api/auth.ts'
import type { SessionUser } from '../api/auth.ts'
import { AuthContext } from './AuthContext.ts'
import type { AuthStatus, AuthValue } from './AuthContext.ts'

interface Props {
  children: ReactNode
}

export default function AuthProvider({ children }: Props) {
  const [status, setStatus] = useState<AuthStatus>('loading')
  const [user, setUser] = useState<SessionUser | null>(null)

  useEffect(() => {
    let cancelled = false
    restoreSession()
      .then((restored) => {
        if (cancelled) return
        setUser(restored)
        setStatus(restored === null ? 'anonymous' : 'authenticated')
      })
      .catch(() => {
        if (!cancelled) setStatus('anonymous')
      })
    return () => {
      cancelled = true
    }
  }, [])

  const login = useCallback(async (identifier: string, password: string) => {
    const signedIn = await apiLogin(identifier, password)
    setUser(signedIn)
    setStatus('authenticated')
  }, [])

  const logout = useCallback(async () => {
    try {
      await apiLogout()
    } catch {
      // The local session ends even when the request fails.
    }
    setUser(null)
    setStatus('anonymous')
  }, [])

  const renameUser = useCallback((fullName: string) => {
    setUser((current) => (current === null ? null : { ...current, full_name: fullName }))
  }, [])

  const value = useMemo<AuthValue>(
    () => ({ status, user, login, logout, renameUser }),
    [status, user, login, logout, renameUser],
  )

  return <AuthContext value={value}>{children}</AuthContext>
}
