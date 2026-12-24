import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { setToken } from '../../api/client'
import { PackageDetailPage } from './PackageDetailPage'
import type { PackageResponse } from '../../api/packages'

function packageItem(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days among Rome’s historic sights.',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'USD',
    ourRating: { average: 4.5, count: 2 },
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    flights: [
      {
        origin: 'IST',
        destination: 'FCO',
        airline: 'ITA Airways',
        flightNumber: 'AZ123',
        departureAt: '2030-01-15T08:30:00',
        displayOrder: 2,
      },
      { flightId: 42, origin: 'FCO', destination: 'IST', displayOrder: 4 },
    ],
    departures: [{ departureDate: '2030-01-15', capacity: 20, remainingCapacity: 18 }],
    hotels: [
      { hotelId: 7, name: 'Hotel del Corso', nights: 2, displayOrder: 0 },
      { hotelId: 8, nights: 1, displayOrder: 3 },
    ],
    activities: [
      {
        activityId: 9,
        name: 'Colosseum tour',
        city: 'Rome',
        durationMinutes: 90,
        dayNumber: 3,
        displayOrder: 5,
      },
      {
        activityId: 4,
        name: 'Food walk',
        city: 'Rome',
        dayNumber: 2,
        displayOrder: 1,
      },
    ],
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function CurrentLocation() {
  const location = useLocation()
  return <p data-testid="location">{`${location.pathname}${location.search}`}</p>
}

function renderPage(url = '/packages/12', authenticated = false, origin = '') {
  window.localStorage.clear()
  if (origin) window.localStorage.setItem('travel-platform.origin-country', origin)
  if (authenticated) setToken('traveler-token')
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/packages/:packageId" element={<PackageDetailPage />} />
            <Route path="/packages" element={<p>all packages page</p>} />
            <Route path="/login" element={<CurrentLocation />} />
            <Route path="/checkout/:bookingId" element={<p>checkout page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function reviewResponse() {
  return {
    content: [
      {
        id: 101,
        rating: 5,
        comment: 'A wonderful city break.',
        authorName: 'Elif D.',
        hotelId: null,
        packageId: 12,
        status: 'PUBLISHED' as const,
        createdAt: '2026-06-01T10:00:00Z',
      },
      {
        id: 102,
        rating: 4,
        comment: 'Great value for Rome.',
        authorName: 'Mert A.',
        hotelId: null,
        packageId: 12,
        status: 'PUBLISHED' as const,
        createdAt: '2026-06-03T10:00:00Z',
      },
    ],
    page: 0,
    size: 5,
    totalElements: 0,
    totalPages: 0,
    rating: { average: 4.5, count: 2 },
  }
}

describe('PackageDetailPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('loads package details, named inclusions, rating and its currency', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(packageItem()))
      .mockResolvedValueOnce(jsonResponse(reviewResponse()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Rome in four days' })).toBeInTheDocument()
    expect(screen.getByText('Rome')).toBeInTheDocument()
    expect(screen.getByText(/4 days · 3 nights/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Choose a departure' })).toBeInTheDocument()
    const departureOption = screen.getByRole('radio', {
      name: /2030-01-15 · 18 of 20 seats available/,
    })
    expect(departureOption).not.toBeChecked()
    const rail = screen.getByRole('complementary', { name: 'Your package' })
    expect(within(rail).getByText('Starting from')).toBeInTheDocument()
    expect(rail.parentElement).toHaveClass('package-detail__rail--starting-price')
    await user.click(departureOption)
    expect(departureOption).toBeChecked()
    expect(rail.parentElement).not.toHaveClass('package-detail__rail--starting-price')
    expect(within(rail).getByText('Total')).toBeInTheDocument()
    expect(within(rail).queryByText('Starting from')).not.toBeInTheDocument()
    expect(screen.getByText('Departure · 2030-01-15 · 18 seats left')).toBeInTheDocument()
    expect(screen.getByText('Four days among Rome’s historic sights.')).toBeInTheDocument()

    const included = screen.getByRole('region', { name: 'What is included' })
    expect(within(included).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      '1Hotel del Corso · 2 nights',
      '2Day 2 · Food walk, Rome',
      'Flight IST → FCO · ITA Airways · AZ123 · 2030-01-15 08:30:00',
      '3Hotel reference #8 · 1 night',
      'Flight FCO → IST · ID 42',
      '4Day 3 · Colosseum tour, Rome · 90 min',
    ])

    expect(within(rail).getByText(/USD\s*612\.00/)).toBeInTheDocument()
    expect(await screen.findByText('A wonderful city break.')).toBeInTheDocument()
    expect(screen.getByLabelText('Average rating')).toHaveTextContent('4.5')
    expect(screen.getByRole('heading', { name: 'Reviews' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All packages' })).toHaveAttribute('href', '/packages')

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toBe('/api/v1/packages/12')
    const reviewsUrl = new URL(fetchMock.mock.calls[1][0] as string)
    expect(reviewsUrl.pathname).toBe('/api/v1/reviews')
    expect(reviewsUrl.searchParams.get('packageId')).toBe('12')
  })

  it('does not allow booking when departure capacity is unavailable or sold out', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        jsonResponse(
          packageItem({
            departures: [
              { departureDate: '2030-01-15', capacity: 20 },
              { departureDate: '2030-02-15', capacity: 20, remainingCapacity: 0 },
            ],
          }),
        ),
      )
    vi.stubGlobal('fetch', fetchMock)

    renderPage()

    expect(await screen.findByRole('radio', { name: /Availability unavailable/ })).toBeDisabled()
    expect(screen.getByRole('radio', { name: /2030-02-15 · Sold out/ })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Book this package' })).toBeDisabled()
  })

  it('limits the traveller count to the selected departure availability', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(
          packageItem({
            departures: [
              { departureDate: '2030-01-15', capacity: 20, remainingCapacity: 1 },
            ],
          }),
        ),
      ),
    )
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('radio', { name: /2030-01-15/ }))
    await user.selectOptions(screen.getByLabelText('Adults'), '2')

    expect(await screen.findByText('Only 1 seat is left on this departure.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Book this package' })).toBeDisabled()

    const children = screen.getByRole('spinbutton', { name: 'Children' })
    await user.clear(children)
    expect(await screen.findByText('Choose one or two adults and between 0 and 15 children.')).toBeInTheDocument()
    await user.type(children, '16')
    expect(await screen.findByText('Choose one or two adults and between 0 and 15 children.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Book this package' })).toBeDisabled()
  })

  it('creates a package booking for the selected departure and continues to checkout', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const pathname = new URL(String(input)).pathname
      if (pathname === '/api/v1/auth/me') {
        return Promise.resolve(
          jsonResponse({
            id: 1,
            email: 'ada@example.com',
            firstName: 'Ada',
            lastName: 'Traveller',
            roles: ['ROLE_USER'],
          }),
        )
      }
      if (pathname === '/api/v1/packages/12') return Promise.resolve(jsonResponse(packageItem()))
      if (pathname === '/api/v1/reviews') return Promise.resolve(jsonResponse(reviewResponse()))
      if (pathname === '/api/v1/bookings' && init?.method === 'POST') {
        return Promise.resolve(jsonResponse({ id: 77 }, 201))
      }
      return Promise.resolve(jsonResponse(null, 404))
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage('/packages/12?departure=2030-01-15&travelers=2', true)

    const bookButton = await screen.findByRole('button', { name: 'Book this package' })
    await waitFor(() => expect(bookButton).toBeEnabled())
    await user.click(bookButton)

    expect(await screen.findByText('checkout page')).toBeInTheDocument()
    const createRequest = fetchMock.mock.calls.find(
      ([input, init]) =>
        new URL(String(input)).pathname === '/api/v1/bookings' && init?.method === 'POST',
    )
    expect(JSON.parse(String(createRequest?.[1]?.body))).toEqual({
      itemType: 'PACKAGE',
      packageId: 12,
      travelerCount: 2,
      adultCount: 2,
      childCount: 0,
      serviceStartDate: '2030-01-15',
      serviceEndDate: '2030-01-18',
      totalAmount: 1224,
      currency: 'USD',
      snapshotDetails: { packageTitle: 'Rome in four days', city: 'Rome' },
    })
  })

  it('uses the two-adult total to price children and sends the party breakdown', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const pathname = new URL(String(input)).pathname
      if (pathname === '/api/v1/auth/me') return Promise.resolve(jsonResponse({
        id: 1, email: 'ada@example.com', firstName: 'Ada', lastName: 'Traveller', roles: ['ROLE_USER'],
      }))
      if (pathname === '/api/v1/packages/12') return Promise.resolve(jsonResponse(packageItem({ doublePriceTotal: 801.01 })))
      if (pathname === '/api/v1/reviews') return Promise.resolve(jsonResponse(reviewResponse()))
      if (pathname === '/api/v1/bookings' && init?.method === 'POST') return Promise.resolve(jsonResponse({ id: 77 }, 201))
      return Promise.resolve(jsonResponse(null, 404))
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    renderPage('/packages/12?departure=2030-01-15', true)
    await screen.findByRole('button', { name: 'Book this package' })
    await user.selectOptions(screen.getByLabelText('Adults'), '2')
    const children = screen.getByRole('spinbutton', { name: 'Children' })
    await user.clear(children)
    await user.type(children, '1')
    expect(screen.getByText(/1,201\.52/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Book this package' }))
    await screen.findByText('checkout page')
    const request = fetchMock.mock.calls.find(([input, init]) =>
      new URL(String(input)).pathname === '/api/v1/bookings' && init?.method === 'POST')
    expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({
      adultCount: 2, childCount: 1, travelerCount: 3, totalAmount: 1201.52,
    })
  })

  it('only offers matching starting flights and books the chosen flight and price', async () => {
    const item = packageItem({
      flights: [], flightOrigin: null, flightDestination: null, airline: null,
      startingOptions: [
        { key: 'us-key', countryCode: 'US', departureDate: '2030-01-15', capacity: 4, remainingCapacity: 3,
          pricePerPerson: 900, flight: { origin: 'JFK', destination: 'FCO', airline: 'US Air', flightNumber: 'US1' },
          returnFlight: { origin: 'FCO', destination: 'JFK', airline: 'US Air', flightNumber: 'US2' } },
        { key: 'us-second', countryCode: 'US', departureDate: '2030-01-20', capacity: 4, remainingCapacity: 2,
          pricePerPerson: 1200, flight: { origin: 'SFO', destination: 'FCO', airline: 'US Air', flightNumber: 'US2' } },
        { key: 'tr-key', countryCode: 'TR', departureDate: '2030-01-15', capacity: 8, remainingCapacity: 7,
          pricePerPerson: 400, flight: { origin: 'IST', destination: 'FCO', airline: 'TR Air', flightNumber: 'TR1' } },
      ],
    })
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const pathname = new URL(String(input)).pathname
      if (pathname === '/api/v1/auth/me') return Promise.resolve(jsonResponse({
        id: 1, email: 'ada@example.com', firstName: 'Ada', lastName: 'Traveller', roles: ['ROLE_USER'],
      }))
      if (pathname === '/api/v1/packages/12') return Promise.resolve(jsonResponse(item))
      if (pathname === '/api/v1/reviews') return Promise.resolve(jsonResponse(reviewResponse()))
      if (pathname === '/api/v1/bookings' && init?.method === 'POST') return Promise.resolve(jsonResponse({ id: 77 }, 201))
      return Promise.resolve(jsonResponse(null, 404))
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    renderPage('/packages/12', true, 'US')

    await screen.findByRole('radio', { name: /2030-01-15 · JFK to FCO/ })
    const rail = within(screen.getByRole('complementary', { name: 'Your package' }))
    expect(rail.getByText('Starting from')).toBeInTheDocument()
    expect(rail.getByText(/USD\s*900\.00/)).toBeInTheDocument()
    expect(rail.queryByText('From')).not.toBeInTheDocument()
    const included = within(screen.getByRole('region', { name: 'What is included' }))
    let rows = included.getAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('Starting flight · JFK → FCO, SFO → FCO · Choose a departure')
    expect(rows[1]).toHaveTextContent('Hotel del Corso')
    expect(rows[2]).toHaveTextContent('Food walk')
    expect(within(rows[0]).queryByText(/IST → FCO/)).not.toBeInTheDocument()
    await user.click(await screen.findByRole('radio', { name: /2030-01-15 · JFK to FCO/ }))
    expect(rail.getByText('Total')).toBeInTheDocument()
    expect(rail.queryByText('Starting from')).not.toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: /IST to FCO/ })).not.toBeInTheDocument()
    rows = included.getAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('Starting flight JFK → FCO · US Air · US1')
    expect(rows[1]).toHaveTextContent('Hotel del Corso')
    expect(rows[2]).toHaveTextContent('Food walk')
    expect(rows[rows.length - 1]).toHaveTextContent('Flight FCO → JFK · US Air · US2')
    await user.click(screen.getByRole('radio', { name: /2030-01-20 · SFO to FCO/ }))
    expect(rail.getByText(/USD\s*1,200\.00/)).toBeInTheDocument()
    expect(included.getAllByRole('listitem')[0]).toHaveTextContent('Starting flight SFO → FCO · US Air · US2')
    await user.click(screen.getByRole('radio', { name: /2030-01-15 · JFK to FCO/ }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Book this package' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Book this package' }))

    expect(await screen.findByText('checkout page')).toBeInTheDocument()
    const request = fetchMock.mock.calls.find(([input, init]) =>
      new URL(String(input)).pathname === '/api/v1/bookings' && init?.method === 'POST')
    expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({
      startingOptionKey: 'us-key', serviceStartDate: '2030-01-15', totalAmount: 900,
    })
  })

  it('does not allow a direct link to book a different country’s option', async () => {
    const item = packageItem({ startingOptions: [
      { key: 'tr-key', countryCode: 'TR', departureDate: '2030-01-15', capacity: 3, remainingCapacity: 3,
        pricePerPerson: 400, flight: { origin: 'IST', destination: 'FCO' } },
    ] })
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(item)))
    renderPage('/packages/12?departure=2030-01-15&startingOption=tr-key', false, 'US')
    expect(await screen.findByText('No upcoming starting flights are available from your selected country.')).toBeInTheDocument()
    const included = within(screen.getByRole('region', { name: 'What is included' }))
    expect(included.getAllByRole('listitem')[0]).toHaveTextContent('Starting flight · No upcoming starting flights')
    expect(included.queryByText(/Starting flight.*IST/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Book this package' })).toBeDisabled()
  })

  it('shows saved details for a flight-only package after selecting a departure', async () => {
    const item = packageItem({
      flights: [], flightOrigin: null, flightDestination: null, airline: null,
      hotels: [], activities: [], days: [],
      startingOptions: [{
        key: 'us-key', countryCode: 'US', departureDate: '2030-01-15', capacity: 4, remainingCapacity: 3,
        pricePerPerson: 900, flight: { offerId: 'expired', origin: 'JFK', destination: 'FCO',
          departureAt: '2030-01-15T08:30:00', arrivalAt: '2030-01-15T20:00:00' },
      }],
    })
    vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) =>
      Promise.resolve(jsonResponse(new URL(String(input)).pathname === '/api/v1/reviews' ? reviewResponse() : item))))
    const user = userEvent.setup()
    renderPage('/packages/12', false, 'US')
    await user.click(await screen.findByRole('radio', { name: /2030-01-15 · JFK to FCO/ }))
    const days = screen.getByRole('region', { name: 'Day by day' })
    await user.click(within(days).getByRole('button', { name: 'Flight details' }))
    expect(within(days).getByText('2030-01-15 08:30:00')).toBeInTheDocument()
    expect(within(days).queryByRole('link', { name: 'Flight details' })).not.toBeInTheDocument()
  })

  it('sends guests to login and preserves their selected departure and traveller count', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(packageItem())))
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('radio', { name: /2030-01-15/ }))
    await user.selectOptions(screen.getByLabelText('Adults'), '2')
    await user.click(screen.getByRole('button', { name: 'Book this package' }))

    const location = await screen.findByTestId('location')
    const next = new URLSearchParams(location.textContent?.split('?')[1]).get('next')
    expect(next).toBe('/packages/12?departure=2030-01-15&adults=2&children=0')
  })

  it('shows the backend not-found message and a link back to packages', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(null, 404, 'Package not found with id: 999')),
    )

    renderPage('/packages/999')

    expect(await screen.findByText('Package not found with id: 999')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All packages' })).toHaveAttribute('href', '/packages')
  })

  it('does not request a package for an invalid route id', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/packages/not-a-number')

    expect(await screen.findByText('This package could not be found')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
