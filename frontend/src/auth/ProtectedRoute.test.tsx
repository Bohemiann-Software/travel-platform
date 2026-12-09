import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { ProtectedRoute } from './ProtectedRoute'
import { RoleRoute } from './RoleRoute'

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<p>login page</p>} />
          <Route path="/forbidden" element={<p>forbidden page</p>} />
          <Route element={<ProtectedRoute />}>
            <Route path="/bookings" element={<p>my bookings</p>} />
          </Route>
          <Route element={<RoleRoute role="ADMIN" />}>
            <Route path="/admin" element={<p>admin area</p>} />
          </Route>
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function signIn(roles: string[]) {
  window.localStorage.setItem('travel-platform.token', 'jwt-123')
  window.localStorage.setItem(
    'travel-platform.user',
    JSON.stringify({ id: 1, email: 'elif@example.com', firstName: 'Elif', lastName: 'K', roles }),
  )
}

describe('route guards', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  it('sends a guest to the login page', async () => {
    renderAt('/bookings')
    expect(await screen.findByText('login page')).toBeInTheDocument()
  })

  it('lets a logged-in traveller through', async () => {
    signIn(['ROLE_USER'])
    renderAt('/bookings')
    expect(await screen.findByText('my bookings')).toBeInTheDocument()
  })

  it('refuses the admin area for a traveller', async () => {
    signIn(['ROLE_USER'])
    renderAt('/admin')
    expect(await screen.findByText('forbidden page')).toBeInTheDocument()
  })

  it('opens the admin area for an admin', async () => {
    signIn(['ROLE_USER', 'ROLE_ADMIN'])
    renderAt('/admin')
    expect(await screen.findByText('admin area')).toBeInTheDocument()
  })
})
