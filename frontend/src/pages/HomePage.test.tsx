import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../api/client'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { HomePage } from './HomePage'

function response(data: unknown, status = 200) {
  return new Response(
    JSON.stringify({ success: status < 400, message: 'Success', data }),
    { status, headers: { 'Content-Type': 'application/json' } },
  )
}

function stubHomeApi(options: {
  user?: unknown
  trips?: unknown
  packages?: unknown
} = {}) {
  const fetchMock = vi.fn((input: RequestInfo | URL) => {
    const { pathname } = new URL(String(input))
    switch (pathname) {
      case '/api/v1/auth/me':
        return Promise.resolve(response(options.user ?? {
          id: 8,
          firstName: 'Ada',
          lastName: 'Smith',
          roles: ['ROLE_USER'],
        }))
      case '/api/v1/health':
        return Promise.resolve(response({
          status: 'UP',
          service: 'travel-platform-backend',
          version: '1.0.0',
        }))
      case '/api/v1/trips':
        return Promise.resolve(response(options.trips ?? []))
      case '/api/v1/packages':
        return Promise.resolve(response(options.packages ?? []))
      case '/api/v1/recommendations/hotels':
      case '/api/v1/recommendations/packages':
        return Promise.resolve(response([]))
      default:
        throw new Error(`Unexpected request to ${pathname}`)
    }
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderHome(authenticated = false) {
  setToken(authenticated ? 'home-token' : null)
  return render(
    <MemoryRouter>
      <AuthProvider>
        <ToastProvider>
          <HomePage />
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('HomePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    setToken(null)
  })

  it('shows the backend health reported by the API (WBS-13.6 completion condition)', async () => {
    stubHomeApi()

    renderHome()

    expect(
      await screen.findByText('travel-platform-backend 1.0.0 — UP'),
    ).toBeInTheDocument()
  })

  it('reports an unreachable backend instead of staying blank', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderHome()

    expect(await screen.findByText(/Backend unreachable/)).toBeInTheDocument()
  })

  it('offers the three search types', () => {
    stubHomeApi()
    renderHome()

    expect(screen.getByRole('tab', { name: 'Flights' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Hotels' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Packages' })).toBeInTheDocument()
  })

  it('shows the nearest upcoming trip and available package departures', async () => {
    stubHomeApi({
      trips: [
        {
          id: 11,
          title: 'Later trip',
          destination: 'Rome',
          startDate: '2099-06-10',
          endDate: '2099-06-15',
          days: [],
        },
        {
          id: 12,
          title: 'Lisbon escape',
          destination: 'Lisbon',
          startDate: '2099-05-10',
          endDate: '2099-05-14',
          days: [
            {
              id: 2,
              dayNumber: 1,
              dayDate: '2099-05-10',
              items: [
                {
                  id: 4,
                  itemType: 'ACTIVITY',
                  bookingId: null,
                  hotelId: null,
                  activityId: 7,
                  title: 'Old town walk',
                  startTime: null,
                  notes: null,
                  position: 0,
                },
              ],
            },
          ],
        },
      ],
      packages: [
        {
          id: 5,
          title: 'Alpine week',
          destination: 'Innsbruck',
          durationDays: 8,
          pricePerPerson: 640,
          currency: 'EUR',
          ourRating: { average: 4.5, count: 6 },
          hotels: [{ hotelId: 3, nights: 7 }],
          departures: [
            { departureDate: '2099-05-02', capacity: 20, remainingCapacity: 0 },
            { departureDate: '2099-05-20', capacity: 20, remainingCapacity: 5 },
          ],
        },
        {
          id: 6,
          title: 'Coastal weekend',
          destination: 'Split',
          durationDays: 3,
          pricePerPerson: 210,
          currency: 'EUR',
          ourRating: { average: null, count: 0 },
          departures: [{ departureDate: '2099-05-12', capacity: 10, remainingCapacity: 2 }],
        },
      ],
    })

    renderHome(true)

    const trip = await screen.findByRole('region', { name: 'Your next trip' })
    expect(await within(trip).findByRole('link', { name: 'Lisbon escape' })).toHaveAttribute(
      'href',
      '/trips/12',
    )
    expect(trip).toHaveTextContent('Lisbon')
    expect(trip).toHaveTextContent('Old town walk')
    expect(trip).not.toHaveTextContent('Later trip')

    const departures = await screen.findByRole('region', { name: 'Packages leaving soon' })
    await within(departures).findByRole('link', { name: 'Coastal weekend' })
    const packageLinks = within(departures).getAllByRole('link')
    expect(packageLinks[1]).toHaveAccessibleName('Coastal weekend')
    expect(packageLinks[1]).toHaveAttribute('href', '/packages/6?departure=2099-05-12')
    expect(packageLinks[2]).toHaveAccessibleName('Alpine week')
    expect(departures).toHaveTextContent('7 nights')
    expect(departures).toHaveTextContent('4.5 / 5')
    expect(departures).toHaveTextContent('EUR 640.00')
    expect(departures).not.toHaveTextContent('2099-05-02')
  })
})
