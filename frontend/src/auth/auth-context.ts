import { createContext, useContext } from 'react'
import type { LoginRequest, RegisterRequest, UserResponse } from '../api/types'

export interface AuthContextValue {
  /** `loading` only during the first render while stored credentials are read. */
  status: 'loading' | 'authenticated' | 'anonymous'
  user: UserResponse | null
  isAuthenticated: boolean
  isAdmin: boolean
  login: (payload: LoginRequest) => Promise<UserResponse>
  register: (payload: RegisterRequest) => Promise<UserResponse>
  logout: () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) {
    throw new Error('useAuth must be used inside <AuthProvider>')
  }
  return value
}
