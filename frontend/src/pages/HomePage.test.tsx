import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../api/client'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { writeOriginCountry } from '../lib/origin-country'
import { HomePage } from './HomePage'

function response(data: unknown, status = 200) {
  return new Response(
    JSON.stringify({ success: status < 400, message: 'Success', data }),
    { status, headers: { 'Content-Type': 'application/json' } },
  )
}

const lisbon = {
  id: 5,
  title: 'Lisbon in four days',
  destination: 'Lisbon',
  durationDays: 4,
  pricePerPerson: 420,
  currency: 'EUR',
  ourRating: { average: 4.6, count: 12 },
  flights: [
    { origin: 'IST', destination: 'LIS', airline: 'Turkish Airlines', departureAt: '2099-05-10T08:40:00' },
    { origin: 'LIS', destination: 'IST', airline: 'Turkish Airlines', departureAt: '2099-05-13T17:15:00' },
  ],
  hotels: [{ hotelId: 3, name: 'Hotel Alfama', nights: 3 }],
  activities: [{ activityId: 1, name: 'Tram 28 tour', city: 'Lisbon', dayNumber: 2, durationMinutes: 120 }],
  departures: [],
}

const booking = {
  id: 40,
  bookingNumber: 'BK-40',
  itemType: 'PACKAGE',
  hotelId: null,
  packageId: 5,
  externalOfferId: null,
  status: 'CONFIRMED',
  travelerCount: 2,
  serviceStartDate: '2099-05-10',
  serviceEndDate: '2099-05-13',
  totalAmount: 840,
  currency: 'EUR',
  snapshotDetails: null,
  expiresAt: '2099-05-01T00:00:00Z',
  cancelledAt: null,
  createdAt: '2099-01-01T00:00:00Z',
}

function stubHomeApi(
  options: { bookings?: unknown[]; packages?: unknown[]; recommendations?: unknown[]; preferences?: unknown } = {},
) {
  const fetchMock = vi.fn((input: RequestInfo | URL) => {
    const { pathname } = new URL(String(input))
    switch (pathname) {
      case '/api/v1/auth/me':
        return Promise.resolve(response({ id: 8, firstName: 'Ada', lastName: 'Smith', roles: ['ROLE_USER'] }))
      case '/api/v1/health':
        return Promise.resolve(
          response({ status: 'UP', service: 'travel-platform-backend', version: '1.0.0' }),
        )
      case '/api/v1/bookings':
        return Promise.resolve(response(options.bookings ?? []))
      case '/api/v1/packages':
        return Promise.resolve(response(options.packages ?? []))
      case '/api/v1/packages/5':
        return Promise.resolve(response(lisbon))
      case '/api/v1/users/me/preferences':
        return Promise.resolve(
          response(
            options.preferences ?? { budgetLevel: 2, travelStyle: 'CULTURE', preferredCities: [], preferredAmenities: [] },
          ),
        )
      case '/api/v1/recommendations/packages':
        return Promise.resolve(response(options.recommendations ?? []))
      default:
        throw new Error(`Unexpected request to ${pathname}`)
    }
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderHome() {
  setToken('home-token')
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

/** The tests of the week take a fixed day as today (only the clock is faked, so waiting still works). */
function today(day: string) {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(`${day}T09:00:00+03:00`))
}

describe('HomePage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    setToken(null)
  })

  it('sends the "Where to?" bar to the search page', () => {
    stubHomeApi()
    renderHome()

    expect(screen.getByRole('link', { name: /Where to\?/ })).toHaveAttribute('href', '/search')
  })

  it('asks a traveller without preferences to fill them in', async () => {
    stubHomeApi({
      preferences: { budgetLevel: null, travelStyle: null, preferredCities: [], preferredAmenities: [] },
    })
    renderHome()

    expect(await screen.findByRole('link', { name: 'Fill in preferences' })).toHaveAttribute(
      'href',
      '/profile?tab=preferences',
    )
  })

  it('shows no preferences bar once something is chosen', async () => {
    stubHomeApi()
    renderHome()

    expect(await screen.findByText('No trip booked yet')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Fill in preferences' })).toBeNull()
  })

  it('invites a traveller without a booked package to browse packages', async () => {
    stubHomeApi()
    renderHome()

    expect(await screen.findByText('No trip booked yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Browse packages' })).toHaveAttribute('href', '/packages')
  })

  it('leaves a trip whose package cannot be opened off the calendar', async () => {
    const fetchMock = stubHomeApi({ bookings: [booking] })
    fetchMock.mockImplementation((input) => {
      const { pathname } = new URL(String(input))
      if (pathname === '/api/v1/auth/me') return Promise.resolve(response({ id: 8, firstName: 'Ada', roles: ['ROLE_USER'] }))
      if (pathname === '/api/v1/bookings') return Promise.resolve(response([booking]))
      if (pathname === '/api/v1/packages/5') return Promise.resolve(new Response(
        JSON.stringify({ success: false, message: 'Package not found with id: 5' }),
        { status: 404, headers: { 'Content-Type': 'application/json' } },
      ))
      if (pathname === '/api/v1/users/me/preferences')
        return Promise.resolve(response({ budgetLevel: 1, travelStyle: null, preferredCities: [], preferredAmenities: [] }))
      return Promise.resolve(response([]))
    })
    renderHome()
    expect(await screen.findByText('No trip booked yet')).toBeInTheDocument()
    expect(screen.queryByText('Trip details unavailable')).not.toBeInTheDocument()
    expect(screen.queryByText('Package not found with id: 5')).not.toBeInTheDocument()
  })

  it('lays the booked trip out day by day and shows the plan of the chosen day', async () => {
    today('2099-05-10')
    const user = userEvent.setup()
    stubHomeApi({ bookings: [booking] })
    renderHome()

    const week = await screen.findByRole('region', { name: 'Your week' })
    // a trip that has not started opens on its first day
    expect(within(week).getByRole('button', { name: /^Sunday 10 May/ })).toHaveAttribute('aria-pressed', 'true')
    const plan = screen.getByRole('region', { name: /^Plan for Sunday 10 May/ })
    expect(plan).toHaveTextContent('08:40')
    expect(plan).toHaveTextContent('Flight IST → LIS')
    expect(plan).toHaveTextContent('Check in · Hotel Alfama')

    await user.click(within(week).getByRole('button', { name: /^Monday 11 May/ }))
    expect(screen.getByRole('region', { name: /^Plan for Monday 11 May/ })).toHaveTextContent('Tram 28 tour')
    expect(screen.getByRole('link', { name: /View package/ })).toHaveAttribute('href', '/packages/5')
  })

  it('shows the starting and return flights saved with the booking', async () => {
    today('2099-05-10')
    const user = userEvent.setup()
    stubHomeApi({ bookings: [{
      ...booking,
      snapshotDetails: {
        route: 'JFK → LIS', flightDepartureAt: '2099-05-10T09:00:00',
        returnRoute: 'LIS → JFK', returnFlightDepartureAt: '2099-05-13T16:00:00',
      },
    }] })
    renderHome()
    const week = await screen.findByRole('region', { name: 'Your week' })
    expect(screen.getByRole('region', { name: /^Plan for Sunday 10 May/ })).toHaveTextContent('Flight JFK → LIS')
    await user.click(within(week).getByRole('button', { name: /^Wednesday 13 May/ }))
    expect(screen.getByRole('region', { name: /^Plan for Wednesday 13 May/ })).toHaveTextContent('Flight LIS → JFK')
  })

  it('moves the week by seven days without limit, also past the end of the trip', async () => {
    today('2099-05-10')
    const user = userEvent.setup()
    stubHomeApi({ bookings: [booking] })
    renderHome()

    const week = await screen.findByRole('region', { name: 'Your week' })
    const next = within(week).getByRole('button', { name: 'Next week' })
    await user.click(next)
    await user.click(next)
    await user.click(next)
    expect(within(week).getByRole('button', { name: /^Sunday 31 May/ })).toHaveTextContent('Free day')
    expect(screen.getByRole('region', { name: /^Plan for Sunday 31 May/ })).toHaveTextContent('outside your trip')

    await user.click(within(week).getByRole('button', { name: 'Back to today' }))
    expect(within(week).getByRole('button', { name: /^Sunday 10 May/ })).toBeInTheDocument()
  })

  it('shows the suggested packages', async () => {
    stubHomeApi({
      packages: [lisbon, { ...lisbon, id: 6, title: 'Quiet one', ourRating: { average: 3, count: 2 } }],
      recommendations: [{ id: 6, personalised: true, title: 'Quiet one', destination: 'Lisbon' }],
    })
    renderHome()

    const picked = await screen.findByRole('region', { name: 'Picked for you' })
    expect(within(picked).getByRole('link', { name: /Quiet one/ })).toHaveAttribute('href', '/packages/6')
    expect(screen.getByRole('link', { name: 'Travel preferences' })).toHaveAttribute(
      'href',
      '/profile?tab=preferences',
    )
  })

  it('does not suggest a package the backend left out, because it is sold out or booked', async () => {
    stubHomeApi({ packages: [lisbon], recommendations: [] })
    renderHome()

    expect(await screen.findByRole('region', { name: 'All packages' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Popular packages' })).not.toBeInTheDocument()
  })

  describe('with a start country', () => {
    const from = (id: number, title: string, originCountryCode: string) => ({ ...lisbon, id, title, originCountryCode })
    const suggest = (id: number, personalised = true) => ({ id, personalised, title: '', destination: 'Lisbon' })

    beforeEach(() => writeOriginCountry('DE'))
    afterEach(() => writeOriginCountry(''))

    it('keeps the best suggestions that start there, however far down the list they are', async () => {
      const elsewhere = [11, 12, 13, 14].map((id) => from(id, `From Rome ${id}`, 'IT'))
      const fetchMock = stubHomeApi({
        packages: [...elsewhere, from(6, 'From Berlin', 'DE'), from(7, 'Also from Berlin', 'DE')],
        recommendations: [...elsewhere.map((item) => suggest(item.id)), suggest(7)],
      })
      renderHome()

      const picked = await screen.findByRole('region', { name: 'Picked for you' })
      expect(within(picked).getAllByRole('link', { name: /From|from/ })).toHaveLength(1)
      expect(within(picked).getByRole('link', { name: /Also from Berlin/ })).toBeInTheDocument()
      const asked = fetchMock.mock.calls.map(([url]) => new URL(String(url))).find((url) => url.pathname.endsWith('/recommendations/packages'))
      expect(asked?.searchParams.get('limit')).toBe('50')
    })

    it('does not call packages personal when none of the personal suggestions start there', async () => {
      stubHomeApi({
        packages: [from(11, 'From Rome', 'IT'), from(6, 'From Berlin', 'DE')],
        recommendations: [suggest(11), suggest(6, false)],
      })
      renderHome()

      const popular = await screen.findByRole('region', { name: 'Popular packages' })
      expect(within(popular).getByRole('link', { name: /From Berlin/ })).toBeInTheDocument()
      expect(screen.queryByText('Picked for you')).not.toBeInTheDocument()
    })
  })

  it('opens the week on today for everyone, also when the holiday starts later', async () => {
    today('2099-05-01')
    const user = userEvent.setup()
    stubHomeApi({ bookings: [booking] })
    renderHome()

    const week = await screen.findByRole('region', { name: 'Your week' })
    expect(within(week).getByRole('button', { name: /^Friday 1 May, today/ })).toHaveAttribute('aria-pressed', 'true')
    expect(within(week).queryByRole('button', { name: /^Sunday 10 May/ })).toBeNull()
    expect(screen.getByRole('region', { name: /^Plan for Friday 1 May/ })).toHaveTextContent('outside your trip')

    await user.click(within(week).getByRole('button', { name: 'Next week' }))
    expect(within(week).getByRole('button', { name: /^Sunday 10 May/ })).toBeInTheDocument()
  })

  it('shows the bookings and kept packages the traveller put on the calendar', async () => {
    today('2099-05-10')
    const user = userEvent.setup()
    window.localStorage.setItem('travel-platform.calendar.8', JSON.stringify(['booking:41', 'package:p1']))
    window.localStorage.setItem(
      'travel-platform.my-packages.8',
      JSON.stringify([
        {
          id: 'p1',
          savedAt: '',
          own: {
            city: 'Rome',
            origin: 'IST',
            startDate: '2099-05-11',
            endDate: '2099-05-13',
            travelers: 1,
            activities: [{ id: 'a1', day: '2099-05-11', title: 'Colosseum', time: '10:00' }],
          },
          plan: { hotel: { stay: { checkIn: '2099-05-11', checkOut: '2099-05-13' }, hotel: { name: 'Hotel Roma' } } },
          bookings: {},
        },
      ]),
    )
    stubHomeApi({
      bookings: [{ ...booking, id: 41, itemType: 'HOTEL', packageId: null, snapshotDetails: { hotelName: 'Bosfor Hotel' } }],
    })
    renderHome()

    // no package holiday: the week is the traveller's own calendar
    const week = await screen.findByRole('region', { name: 'Your week' })
    expect(within(week).getByRole('button', { name: /^Sunday 10 May/ })).toHaveTextContent('Check in · Bosfor Hotel')
    expect(within(screen.getByRole('region', { name: /^Plan for Sunday 10 May/ })).getByRole('link', { name: 'Hotel details' })).toHaveAttribute('href', '/bookings/41')
    await user.click(within(week).getByRole('button', { name: /^Monday 11 May/ }))
    const plan = screen.getByRole('region', { name: /^Plan for Monday 11 May/ })
    expect(plan).toHaveTextContent('Colosseum')
    // every entry leads to its own details: the kept package of that day
    expect(within(plan).getAllByRole('link', { name: 'Package details' })[0]).toHaveAttribute('href', '/my-packages/p1')
    expect(plan).toHaveTextContent('Check in · Hotel Roma')
    expect(screen.queryByRole('link', { name: /View package/ })).toBeNull()
  })
})
