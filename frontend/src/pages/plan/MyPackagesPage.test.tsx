import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { jsonResponse } from '../flights/test-data'
import { MyPackagesPage } from './MyPackagesPage'
import { savePackage } from './saved-packages'

vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ isAuthenticated: true, user: { id: 7 } }) }))

describe('MyPackagesPage', () => {
  beforeEach(() => window.localStorage.clear())

  it('says so when nothing was kept', () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse([]))))
    render(
      <MemoryRouter>
        <MyPackagesPage />
      </MemoryRouter>,
    )
    expect(screen.getByText('No packages yet')).toBeInTheDocument()
  })

  it('shows a kept package with the state of its flight', async () => {
    savePackage(7, {
      id: 'p1',
      savedAt: '',
      own: { city: 'Lisbon', origin: 'IST', startDate: '2027-01-10', endDate: '2027-01-13', travelers: 2, activities: [] },
      plan: { flight: { travelers: 2, offer: { offerId: 'o', totalAmount: 100, currency: 'EUR', slices: [] } } } as never,
      bookings: { flight: 31 },
    })
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.resolve(jsonResponse([{ id: 31, status: 'PENDING_PAYMENT' }]))),
    )
    render(
      <MemoryRouter>
        <MyPackagesPage />
      </MemoryRouter>,
    )
    expect(screen.getByRole('heading', { name: 'Lisbon' })).toBeInTheDocument()
    expect(await screen.findByText('Pending payment')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to the package' })).toHaveAttribute('href', '/my-packages/p1')
  })
})
