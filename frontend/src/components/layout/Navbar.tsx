import { useEffect, useId, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/auth-context'
import { Button } from '../form/Button'

/**
 * The four places the design flow puts in the bar, in its order: the search
 * itself, the packages, the trips being planned and the bookings already made.
 * Flights and hotels are not separate items there — they are tabs inside the
 * search — so following a flight or a hotel route keeps "Search" marked.
 */
const LINKS = [
  { to: '/', label: 'Search', owns: ['/flights', '/hotels'], member: false },
  { to: '/packages', label: 'Packages', owns: [], member: false },
  { to: '/trips', label: 'My trips', owns: [], member: true },
  { to: '/bookings', label: 'Bookings', owns: ['/checkout'], member: true },
]

/** First letters of the name, for the round chip the flow puts beside it. */
function initials(first?: string, last?: string) {
  const letters = `${first?.[0] ?? ''}${last?.[0] ?? ''}`.trim()
  return letters === '' ? '?' : letters.toUpperCase()
}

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
  const location = useLocation()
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

  const path = location.pathname
  const isCurrent = (link: (typeof LINKS)[number]) =>
    link.to === '/'
      ? path === '/' || link.owns.some((prefix) => path.startsWith(prefix))
      : path === link.to || path.startsWith(`${link.to}/`) ||
        link.owns.some((prefix) => path.startsWith(prefix))

  return (
    <nav className="navbar" aria-label="Main">
      <div className="navbar__inner">
        <Link className="navbar__brand" to="/" onClick={close}>
          <span className="navbar__mark" aria-hidden="true">
            T
          </span>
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
            {LINKS.filter((link) => !link.member || isAuthenticated).map((link) => (
              <li key={link.to}>
                <Link
                  className="navbar__link"
                  to={link.to}
                  aria-current={isCurrent(link) ? 'page' : undefined}
                  onClick={close}
                >
                  {link.label}
                </Link>
              </li>
            ))}
            {isAdmin ? (
              <li>
                <Link
                  className="navbar__link"
                  to="/admin"
                  aria-current={path.startsWith('/admin') ? 'page' : undefined}
                  onClick={close}
                >
                  Admin
                </Link>
              </li>
            ) : null}
          </ul>

          <div className="navbar__auth">
            {isAuthenticated ? (
              <>
                <Link className="navbar__user" to="/profile" onClick={close}>
                  <span className="navbar__avatar" aria-hidden="true">
                    {initials(user?.firstName, user?.lastName)}
                  </span>
                  {user?.firstName ?? 'My profile'}
                </Link>
                <Button variant="on-primary" size="sm" onClick={handleLogout}>
                  Log out
                </Button>
              </>
            ) : (
              <>
                <Button variant="on-primary" size="sm" onClick={() => go('/login')}>
                  Log in
                </Button>
                <Button variant="accent" size="sm" onClick={() => go('/register')}>
                  Create account
                </Button>
              </>
            )}
          </div>
        </div>
      </div>
    </nav>
  )
}
