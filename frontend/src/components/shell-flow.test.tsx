import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AppLayout } from './layout/AppLayout'
import { AdminLayout } from './layout/AdminLayout'
import { SegmentedTabs } from './data/SegmentedTabs'
import { StatCard } from './data/StatCard'
import { AuthProvider } from '../auth/AuthProvider'

/**
 * What the shell promises the design flow (docs/ui/flow). These are the parts
 * every module page inherits, so breaking one of them changes twenty screens
 * at once rather than one.
 */
function renderAt(ui: React.ReactNode, path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>{ui}</AuthProvider>
    </MemoryRouter>,
  )
}

function travellerShell(path: string) {
  return renderAt(
    <Routes>
      <Route element={<AppLayout />}>
        <Route path="*" element={<p>page body</p>} />
      </Route>
    </Routes>,
    path,
  )
}

/** Signs a user in by storing a token and stubbing GET /auth/me. */
function signIn(role: string) {
  window.localStorage.setItem('travel-platform.token', 'jwt-123')
  vi.stubGlobal(
    'fetch',
    vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          message: 'ok',
          data: {
            id: 1,
            firstName: 'İnci',
            lastName: 'Ganbarlı',
            email: 'inci@example.com',
            roles: [role],
          },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      ),
    ),
  )
}

describe('navigation of the design flow', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('carries the three items of the flow, with the member ones hidden from a guest', () => {
    travellerShell('/')
    const nav = screen.getByRole('navigation', { name: 'Main' })

    expect(within(nav).getByRole('link', { name: 'Shahrud' })).toHaveAttribute('href', '/')
    expect(within(nav).getByRole('link', { name: 'Search' })).toBeInTheDocument()
    expect(within(nav).getByRole('link', { name: 'Packages' })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'My bookings' })).not.toBeInTheDocument()
  })

  it('shows the member items and the user chip once signed in', async () => {
    signIn('ROLE_USER')
    travellerShell('/')
    const nav = screen.getByRole('navigation', { name: 'Main' })

    expect(await within(nav).findByRole('link', { name: 'My bookings' })).toBeInTheDocument()
    expect(within(nav).queryByRole('link', { name: 'My trips' })).not.toBeInTheDocument()
    // the chip is the initials beside the first name, and it opens the profile
    expect(within(nav).getByRole('link', { name: /İnci/ })).toHaveAttribute('href', '/profile')
  })

  it('keeps Search marked while a hotel or flight route is open', () => {
    travellerShell('/hotels?city=Istanbul')
    const nav = screen.getByRole('navigation', { name: 'Main' })

    expect(within(nav).getByRole('link', { name: 'Search' })).toHaveAttribute(
      'aria-current',
      'page',
    )
    expect(within(nav).getByRole('link', { name: 'Packages' })).not.toHaveAttribute('aria-current')
  })

  it('offers the admin area only to an admin', async () => {
    signIn('ROLE_USER')
    const traveller = travellerShell('/')
    await within(screen.getByRole('navigation', { name: 'Main' })).findByRole('link', { name: 'My bookings' })
    expect(screen.queryByRole('link', { name: 'Admin' })).not.toBeInTheDocument()
    traveller.unmount()

    signIn('ROLE_ADMIN')
    travellerShell('/')
    expect(await screen.findByRole('link', { name: 'Admin' })).toHaveAttribute('href', '/admin')
  })
})

describe('admin rail', () => {
  beforeEach(() => {
    window.localStorage.clear()
    signIn('ROLE_ADMIN')
  })

  it('replaces the traveller navbar with its own sections and sign out', () => {
    renderAt(
      <Routes>
        <Route path="/admin" element={<AdminLayout />}>
          <Route index element={<p>overview body</p>} />
        </Route>
      </Routes>,
      '/admin',
    )

    // the flow gives the admin its own screen: no traveller navigation on it
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()

    const rail = screen.getByRole('navigation', { name: 'Admin sections' })
    for (const label of ['Overview', 'Bookings', 'Users', 'Packages', 'Reviews']) {
      expect(within(rail).getByRole('link', { name: label })).toBeInTheDocument()
    }
    expect(within(rail).queryByRole('link', { name: 'Offerings' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Shahrud Agency admin' })).toHaveAttribute('href', '/')
    expect(within(rail).getByRole('link', { name: 'Overview' })).toHaveAttribute(
      'aria-current',
      'page',
    )

    // it still brings the two things every page needs
    expect(screen.getByRole('link', { name: 'Skip to content' })).toHaveAttribute('href', '#main')
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main')
    expect(screen.getByRole('button', { name: 'Sign out' })).toBeInTheDocument()
  })
})

describe('shared pieces the module pages inherit', () => {
  it('reports which filter chip is on, and its count', async () => {
    const user = userEvent.setup()

    function Harness() {
      const [value, setValue] = useState('all')
      return (
        <SegmentedTabs
          label="Booking status"
          value={value}
          onChange={setValue}
          options={[
            { value: 'all', label: 'All', count: 6 },
            { value: 'upcoming', label: 'Upcoming', count: 4 },
          ]}
        />
      )
    }

    render(<Harness />)
    expect(screen.getByRole('button', { name: /^All/ })).toHaveAttribute('aria-pressed', 'true')

    await user.click(screen.getByRole('button', { name: /^Upcoming/ }))
    expect(screen.getByRole('button', { name: /^Upcoming/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByRole('button', { name: /^All/ })).toHaveAttribute('aria-pressed', 'false')
  })

  it('states a trend as text, not only as a colour', () => {
    render(<StatCard label="Bookings" value="412" note="+8% on previous 14 days" tone="up" />)

    expect(screen.getByText('412')).toBeInTheDocument()
    expect(screen.getByText('+8% on previous 14 days')).toBeInTheDocument()
  })
})
