import { useContext } from 'react'
import { AuthContext } from './AuthContext.ts'
import type { AuthValue } from './AuthContext.ts'

export function useAuth(): AuthValue {
  const value = useContext(AuthContext)
  if (value === null) throw new Error('useAuth must be used inside AuthProvider')
  return value
}
