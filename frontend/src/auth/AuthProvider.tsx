import { useCallback, useEffect, useMemo, useState } from 'react'
import { getToken, setToken, UNAUTHORIZED_EVENT } from '../api/client'
import * as authApi from '../api/auth'
import { hasRole } from '../api/types'
import type {
  LoginRequest,
  RegisterRequest,
  UpdateProfileRequest,
  UserResponse,
} from '../api/types'
import { AuthContext, type AuthContextValue } from './auth-context'

/**
 * Hydrates the authenticated user on mount from `GET /auth/me` whenever a JWT
 * is stored in localStorage, rather than caching the user object client-side.
 */
export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserResponse | null>(null)
  const [status, setStatus] = useState<AuthContextValue['status']>(() =>
    getToken() ? 'loading' : 'anonymous',
  )

  const logout = useCallback(() => {
    setToken(null)
    setUser(null)
    setStatus('anonymous')
  }, [])

  useEffect(() => {
    const handler = () => logout()
    window.addEventListener(UNAUTHORIZED_EVENT, handler)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, handler)
  }, [logout])

  useEffect(() => {
    if (!getToken()) return
    const controller = new AbortController()
    let active = true

    authApi
      .me(controller.signal)
      .then((nextUser) => {
        if (!active) return
        setUser(nextUser)
        setStatus('authenticated')
      })
      .catch(() => {
        if (!active || controller.signal.aborted) return
        logout()
      })

    return () => {
      active = false
      controller.abort()
    }
  }, [logout])

  const applySession = useCallback((token: string, nextUser: UserResponse) => {
    setToken(token)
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

  const updateProfile = useCallback(async (payload: UpdateProfileRequest) => {
    const updated = await authApi.updateMyProfile(payload)
    setUser(updated)
    setStatus('authenticated')
    return updated
  }, [])

  const refreshUser = useCallback(async () => {
    const current = await authApi.me()
    setUser(current)
    setStatus('authenticated')
    return current
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      isAuthenticated: status === 'authenticated' && user !== null,
      isAdmin: hasRole(user?.roles, 'ADMIN'),
      login,
      register,
      updateProfile,
      refreshUser,
      logout,
    }),
    [status, user, login, register, updateProfile, refreshUser, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
