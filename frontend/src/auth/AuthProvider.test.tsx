import { render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './auth-context'
import { getToken, setToken } from '../api/client'

function AuthProbe() {
  const { status, user, isAuthenticated, isAdmin } = useAuth()
  return (
    <div>
      <span data-testid="status">{status}</span>
      <span data-testid="email">{user?.email ?? 'none'}</span>
      <span data-testid="authenticated">{String(isAuthenticated)}</span>
      <span data-testid="admin">{String(isAdmin)}</span>
    </div>
  )
}

function envelope(data: unknown, status = 200) {
  return new Response(JSON.stringify({ success: status < 400, message: 'ok', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('AuthProvider', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('stays anonymous without calling /auth/me when no token is stored', () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    )

    expect(screen.getByTestId('status')).toHaveTextContent('anonymous')
    expect(screen.getByTestId('email')).toHaveTextContent('none')
    expect(screen.getByTestId('authenticated')).toHaveTextContent('false')
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('hydrates user from GET /auth/me when a token is stored', async () => {
    setToken('jwt-valid')
    const fetchMock = vi.fn().mockResolvedValue(
      envelope({
        id: 7,
        email: 'admin@example.com',
        firstName: 'Ada',
        lastName: 'Lovelace',
        active: true,
        roles: ['ROLE_USER', 'ROLE_ADMIN'],
      }),
    )
    vi.stubGlobal('fetch', fetchMock)

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    )

    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'))
    expect(screen.getByTestId('email')).toHaveTextContent('admin@example.com')
    expect(screen.getByTestId('authenticated')).toHaveTextContent('true')
    expect(screen.getByTestId('admin')).toHaveTextContent('true')
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/auth/me')
  })

  it('clears the token and falls back to anonymous when GET /auth/me returns 401', async () => {
    setToken('jwt-expired')
    const fetchMock = vi.fn().mockResolvedValue(envelope(null, 401))
    vi.stubGlobal('fetch', fetchMock)

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    )

    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'))
    expect(screen.getByTestId('email')).toHaveTextContent('none')
    expect(getToken()).toBeNull()
  })
})
