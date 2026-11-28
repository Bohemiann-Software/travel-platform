import { NavLink, Outlet } from 'react-router-dom'
import { PageHeader } from './PageHeader'

const ADMIN_LINKS = [
  { to: '/admin', label: 'Dashboard', end: true },
  { to: '/admin/users', label: 'Users' },
  { to: '/admin/bookings', label: 'Bookings' },
  { to: '/admin/packages', label: 'Packages' },
  { to: '/admin/activities', label: 'Activities' },
  { to: '/admin/reviews', label: 'Reviews' },
]

/** Sidebar layout for the admin area (Figure 12 and 13). */
export function AdminLayout() {
  return (
    <>
      <PageHeader title="Administration" subtitle="Admin only (FR-36)" />
      <div className="admin-layout">
        <nav className="admin-layout__nav" aria-label="Admin sections">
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
        <div>
          <Outlet />
        </div>
      </div>
    </>
  )
}
