import { Link, NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/auth-context'
import { Button } from '../form/Button'

const PUBLIC_LINKS = [
  { to: '/flights', label: 'Flights' },
  { to: '/hotels', label: 'Hotels' },
  { to: '/packages', label: 'Packages' },
]

const MEMBER_LINKS = [
  { to: '/trips', label: 'My Trips' },
  { to: '/bookings', label: 'My Bookings' },
]

/** Main navigation. Member and admin links appear only when allowed. */
export function Navbar() {
  const { isAuthenticated, isAdmin, user, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/')
  }

  return (
    <nav className="navbar" aria-label="Main">
      <div className="navbar__inner">
        <Link className="navbar__brand" to="/">
          TravelPlatform
        </Link>
        <ul className="navbar__links">
          {PUBLIC_LINKS.map((link) => (
            <li key={link.to}>
              <NavLink className="navbar__link" to={link.to}>
                {link.label}
              </NavLink>
            </li>
          ))}
          {isAuthenticated
            ? MEMBER_LINKS.map((link) => (
                <li key={link.to}>
                  <NavLink className="navbar__link" to={link.to}>
                    {link.label}
                  </NavLink>
                </li>
              ))
            : null}
          {isAdmin ? (
            <li>
              <NavLink className="navbar__link" to="/admin">
                Admin
              </NavLink>
            </li>
          ) : null}
        </ul>
        <span className="navbar__spacer" />
        <div className="navbar__auth">
          {isAuthenticated ? (
            <>
              <NavLink className="navbar__link navbar__user" to="/profile">
                {user?.firstName ?? 'My profile'}
              </NavLink>
              <Button variant="on-primary" size="sm" onClick={handleLogout}>
                Log out
              </Button>
            </>
          ) : (
            <>
              <Button variant="on-primary" size="sm" onClick={() => navigate('/login')}>
                Log in
              </Button>
              <Button variant="on-primary" size="sm" onClick={() => navigate('/register')}>
                Register
              </Button>
            </>
          )}
        </div>
      </div>
    </nav>
  )
}
