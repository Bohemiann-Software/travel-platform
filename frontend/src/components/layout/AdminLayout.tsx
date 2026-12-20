import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/auth-context'
import { SkipLink } from './SkipLink'

/**
 * The sections of the admin rail, in the order of the design flow
 * (screens 18 to 23). "Offerings" is what the flow calls the catalogue of
 * hotels, flights and activities the agency keeps itself.
 */
const ADMIN_LINKS = [
  { to: '/admin', label: 'Overview', end: true },
  { to: '/admin/bookings', label: 'Bookings' },
  { to: '/admin/users', label: 'Users' },
  { to: '/admin/packages', label: 'Packages' },
  { to: '/admin/activities', label: 'Offerings' },
  { to: '/admin/reviews', label: 'Reviews' },
  { to: '/admin/slides', label: 'Slides' },
]

/**
 * Frame of the admin area (FR-32, design flow screens 18 to 25).
 *
 * The flow gives the admin its own screen rather than a page inside the
 * traveller site: a dark rail on the left carries the sections and the signed
 * in admin, and the content fills the rest. So this layout replaces the
 * traveller navbar instead of sitting under it, and brings its own skip link
 * and `main`.
 */
export function AdminLayout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/')
  }

  return (
    <div className="admin-shell">
      <SkipLink targetId="main" />

      <div className="admin-rail">
        <Link className="admin-rail__brand" to="/">
          <span className="admin-rail__mark" aria-hidden="true">
            T
          </span>
          <span>
            TravelPlatform
            <span className="admin-rail__role">Agency admin</span>
          </span>
        </Link>

        <nav className="admin-rail__nav" aria-label="Admin sections">
          <ul>
            {ADMIN_LINKS.map((link) => (
              <li key={link.to}>
                <NavLink to={link.to} end={link.end}>
                  {link.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>

        <div className="admin-rail__foot">
          <p className="admin-rail__who">
            {user ? `${user.firstName} ${user.lastName}` : 'Signed in'} · Admin
          </p>
          <button type="button" className="admin-rail__signout" onClick={handleLogout}>
            Sign out
          </button>
        </div>
      </div>

      {/* tabIndex -1 so the skip link can move focus here */}
      <main className="admin-shell__main" id="main" tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  )
}
