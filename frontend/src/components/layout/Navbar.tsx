import { useEffect, useId, useState } from 'react'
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

/**
 * Main navigation. Member and admin links appear only when allowed.
 *
 * Below 768px the links and the auth buttons collapse behind a menu button
 * (UI design v1.0, section 5). The button carries `aria-expanded` and
 * `aria-controls`, the menu closes on navigation and on Escape, so it is
 * usable with a keyboard and announced correctly.
 */
export function Navbar() {
  const { isAuthenticated, isAdmin, user, logout } = useAuth()
  const navigate = useNavigate()
  const menuId = useId()
  const [open, setOpen] = useState(false)

  // a link was followed: the menu has done its job
  const close = () => setOpen(false)

  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open])

  const go = (path: string) => {
    close()
    navigate(path)
  }

  const handleLogout = () => {
    close()
    logout()
    navigate('/')
  }

  return (
    <nav className="navbar" aria-label="Main">
      <div className="navbar__inner">
        <Link className="navbar__brand" to="/" onClick={close}>
          TravelPlatform
        </Link>

        <button
          type="button"
          className="navbar__toggle"
          aria-expanded={open}
          aria-controls={menuId}
          onClick={() => setOpen((current) => !current)}
        >
          <span aria-hidden="true">{open ? '✕' : '☰'}</span>
          <span className="visually-hidden">{open ? 'Close menu' : 'Open menu'}</span>
          Menu
        </button>

        <div className={`navbar__menu${open ? ' navbar__menu--open' : ''}`} id={menuId}>
          <ul className="navbar__links">
            {PUBLIC_LINKS.map((link) => (
              <li key={link.to}>
                <NavLink className="navbar__link" to={link.to} onClick={close}>
                  {link.label}
                </NavLink>
              </li>
            ))}
            {isAuthenticated
              ? MEMBER_LINKS.map((link) => (
                  <li key={link.to}>
                    <NavLink className="navbar__link" to={link.to} onClick={close}>
                      {link.label}
                    </NavLink>
                  </li>
                ))
              : null}
            {isAdmin ? (
              <li>
                <NavLink className="navbar__link" to="/admin" onClick={close}>
                  Admin
                </NavLink>
              </li>
            ) : null}
          </ul>

          <div className="navbar__auth">
            {isAuthenticated ? (
              <>
                <NavLink className="navbar__link navbar__user" to="/profile" onClick={close}>
                  {user?.firstName ?? 'My profile'}
                </NavLink>
                <Button variant="on-primary" size="sm" onClick={handleLogout}>
                  Log out
                </Button>
              </>
            ) : (
              <>
                <Button variant="on-primary" size="sm" onClick={() => go('/login')}>
                  Log in
                </Button>
                <Button variant="on-primary" size="sm" onClick={() => go('/register')}>
                  Register
                </Button>
              </>
            )}
          </div>
        </div>
      </div>
    </nav>
  )
}
