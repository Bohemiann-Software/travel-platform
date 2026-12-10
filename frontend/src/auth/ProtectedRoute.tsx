import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from './auth-context'
import { Spinner } from '../components/data/Spinner'

/**
 * Route guard for traveller-only pages (trips, bookings, checkout, profile).
 * Guests are sent to /login with a `next` parameter so they come back to the
 * page they asked for.
 */
export function ProtectedRoute() {
  const { status, isAuthenticated } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <Spinner label="Checking your session" />
  }

  if (!isAuthenticated) {
    const next = encodeURIComponent(`${location.pathname}${location.search}`)
    return <Navigate to={`/login?next=${next}`} replace />
  }

  return <Outlet />
}
