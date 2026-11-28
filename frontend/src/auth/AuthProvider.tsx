import { useCallback, useEffect, useMemo, useState } from 'react'
import { setToken, UNAUTHORIZED_EVENT } from '../api/client'
import * as authApi from '../api/auth'
import { hasRole } from '../api/types'
import type { LoginRequest, RegisterRequest, UserResponse } from '../api/types'
import { AuthContext, type AuthContextValue } from './auth-context'

const USER_STORAGE_KEY = 'travel-platform.user'

/**
 * The backend has no `GET /auth/me` endpoint yet (asked from Murat, WBS-1.1),
 * so the user returned by login/register is cached next to the token and
 * restored on reload. When the endpoint exists, replace the cache with a
 * fetch and keep the rest of this provider unchanged.
 */
function readStoredUser(): UserResponse | null {
  try {
    const raw = window.localStorage.getItem(USER_STORAGE_KEY)
    return raw ? (JSON.parse(raw) as UserResponse) : null
  } catch {
    return null
  }
}

function writeStoredUser(user: UserResponse | null): void {
  try {
    if (user) {
      window.localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(user))
    } else {
      window.localStorage.removeItem(USER_STORAGE_KEY)
    }
  } catch {
    // ignore unavailable storage
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  // read once during the first render, so no state is written from an effect
  const [user, setUser] = useState<UserResponse | null>(readStoredUser)
  const [status, setStatus] = useState<AuthContextValue['status']>(() =>
    readStoredUser() ? 'authenticated' : 'anonymous',
  )

  const logout = useCallback(() => {
    setToken(null)
    writeStoredUser(null)
    setUser(null)
    setStatus('anonymous')
  }, [])

  useEffect(() => {
    const handler = () => logout()
    window.addEventListener(UNAUTHORIZED_EVENT, handler)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, handler)
  }, [logout])

  const applySession = useCallback((token: string, nextUser: UserResponse) => {
    setToken(token)
    writeStoredUser(nextUser)
    setUser(nextUser)
    setStatus('authenticated')
    return nextUser
  }, [])

  const login = useCallback(
    async (payload: LoginRequest) => {
      const response = await authApi.login(payload)
      return applySession(response.token, response.user)
    },
    [applySession],
  )

  const register = useCallback(
    async (payload: RegisterRequest) => {
      const response = await authApi.register(payload)
      return applySession(response.token, response.user)
    },
    [applySession],
  )

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      isAuthenticated: status === 'authenticated' && user !== null,
      isAdmin: hasRole(user?.roles, 'ADMIN'),
      login,
      register,
      logout,
    }),
    [status, user, login, register, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
