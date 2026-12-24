import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { jsonResponse } from '../flights/test-data'
import { MyPackagesPage } from './MyPackagesPage'
import { listPackages, savePackage } from './saved-packages'

vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ isAuthenticated: true, user: { id: 7 } }) }))

describe('MyPackagesPage', () => {
  beforeEach(() => window.localStorage.clear())

  it('says so when nothing was kept', () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse([]))))
    render(
      <MemoryRouter>
        <ToastProvider>
          <MyPackagesPage />
        </ToastProvider>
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
        <ToastProvider>
          <MyPackagesPage />
        </ToastProvider>
      </MemoryRouter>,
    )
    expect(screen.getByRole('heading', { name: 'Lisbon' })).toBeInTheDocument()
    expect(await screen.findByText('Pending payment')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to the package' })).toHaveAttribute('href', '/my-packages/p1')
  })

  function keepTwo() {
    for (const [id, city] of [['p1', 'Lisbon'], ['p2', 'Athens']]) {
      savePackage(7, {
        id,
        savedAt: '',
        own: { city, origin: 'IST', startDate: '2027-01-10', endDate: '2027-01-13', travelers: 1, activities: [] },
        plan: {} as never,
        bookings: {},
      })
    }
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse([]))))
    render(
      <MemoryRouter>
        <ToastProvider>
          <MyPackagesPage />
        </ToastProvider>
      </MemoryRouter>,
    )
  }

  it('moves a package up or down and keeps the order', async () => {
    keepTwo()
    const user = userEvent.setup()
    // the newest is on top: Athens, then Lisbon
    expect(screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)).toEqual(['Athens', 'Lisbon'])

    await user.click(within(screen.getByRole('group', { name: 'Move Athens' })).getByRole('button', { name: 'Move down' }))
    expect(screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)).toEqual(['Lisbon', 'Athens'])
    expect(listPackages(7).map((item) => item.id)).toEqual(['p1', 'p2'])
    expect(within(screen.getByRole('group', { name: 'Move Lisbon' })).getByRole('button', { name: 'Move up' })).toBeDisabled()
  })

  it('lets the traveller name a package, and the city is the name again when it is cleared', async () => {
    keepTwo()
    const user = userEvent.setup()
    await user.click(screen.getAllByRole('button', { name: 'Rename' })[0])
    await user.type(screen.getByRole('textbox', { name: 'Package name' }), 'Winter sun')
    await user.click(screen.getByRole('button', { name: 'Save name' }))
    expect(screen.getByRole('heading', { name: 'Winter sun' })).toBeInTheDocument()
    expect(listPackages(7).find((item) => item.id === 'p2')?.own.name).toBe('Winter sun')

    await user.click(screen.getAllByRole('button', { name: 'Rename' })[0])
    await user.clear(screen.getByRole('textbox', { name: 'Package name' }))
    await user.click(screen.getByRole('button', { name: 'Save name' }))
    expect(screen.getByRole('heading', { name: 'Athens' })).toBeInTheDocument()
  })

  it('shows an uploaded cover photo from the address of the backend', async () => {
    savePackage(7, {
      id: 'p3',
      savedAt: '',
      own: { city: 'Oslo', origin: 'IST', startDate: '2027-01-10', endDate: '2027-01-13', travelers: 1, activities: [], coverPhoto: '/uploads/oslo.jpg' },
      plan: {} as never,
      bookings: {},
    })
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse([]))))
    const { container } = render(
      <MemoryRouter>
        <ToastProvider>
          <MyPackagesPage />
        </ToastProvider>
      </MemoryRouter>,
    )
    const photo = container.querySelector('img.my-package__photo') as HTMLImageElement
    expect(photo.getAttribute('src')).toMatch(/^https?:\/\/.+\/uploads\/oslo\.jpg$/)
    expect(screen.getByRole('button', { name: 'Remove photo' })).toBeInTheDocument()
  })

  it('puts a package on the calendar of the home page', async () => {
    keepTwo()
    const user = userEvent.setup()
    await user.click(screen.getAllByRole('button', { name: 'Add to calendar' })[0])
    expect(screen.getByRole('button', { name: 'Added ✓' })).toBeInTheDocument()
    expect(JSON.parse(window.localStorage.getItem('travel-platform.calendar.7') ?? '[]')).toEqual(['package:p2'])
  })
})
