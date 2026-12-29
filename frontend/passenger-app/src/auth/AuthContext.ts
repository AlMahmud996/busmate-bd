import { createContext } from 'react'
import type { SessionUser } from '../api/auth.ts'

export type AuthStatus = 'loading' | 'anonymous' | 'authenticated'

export interface AuthValue {
  status: AuthStatus
  user: SessionUser | null
  login: (identifier: string, password: string) => Promise<void>
  logout: () => Promise<void>
  renameUser: (fullName: string) => void
}

export const AuthContext = createContext<AuthValue | null>(null)
