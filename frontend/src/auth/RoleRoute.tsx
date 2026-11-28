import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { hasRole } from '../api/types'
import type { RoleType } from '../api/types'
import { useAuth } from './auth-context'
import { Spinner } from '../components/data/Spinner'

/**
 * Route guard for pages that need a role (admin pages, FR-36).
 * A logged-in user without the role gets the 403 page, a guest gets /login.
 */
export function RoleRoute({ role }: { role: RoleType }) {
  const { status, isAuthenticated, user } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <Spinner label="Checking your permissions" />
  }

  if (!isAuthenticated) {
    const next = encodeURIComponent(`${location.pathname}${location.search}`)
    return <Navigate to={`/login?next=${next}`} replace />
  }

  if (!hasRole(user?.roles, role)) {
    return <Navigate to="/forbidden" replace />
  }

  return <Outlet />
}
