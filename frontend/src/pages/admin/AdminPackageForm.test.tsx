import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import type { PackageResponse } from '../../api/packages'
import { AdminPackageForm } from './AdminPackageForm'

function packageItem(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days in Rome',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'USD',
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    flights: [{ origin: 'IST', destination: 'FCO', airline: 'ITA Airways' }],
    departures: [{ departureDate: '2030-01-15', capacity: 20 }],
    hotels: [{ hotelId: 7, nights: 3 }],
    activities: [{ activityId: 9, dayNumber: 2 }],
    ...overrides,
  }
}

function storedHotels() {
  return [
    {
      hotelId: 7,
      source: 'MOCK',
      externalId: 'rome-hotel-7',
      name: 'Hotel del Corso',
      city: 'Rome',
      countryCode: 'IT',
      ourRating: { average: null, count: 0 },
      amenities: [],
    },
    {
      hotelId: 8,
      source: 'MOCK',
      externalId: 'rome-hotel-8',
      name: 'Roma Central',
      city: 'Rome',
      countryCode: 'IT',
      ourRating: { average: null, count: 0 },
      amenities: [],
    },
  ]
}

function flightSearchResult(origin: string, destination: string, date: string) {
  const departingAtLocal = `${date}T08:30:00`
  const arrivingAtLocal = `${date}T10:45:00`
  return {
    content: [{
      offerId: `${origin}-${destination}-${date}`,
      source: 'MOCK',
      airlineName: 'ITA Airways',
      airlineCode: 'AZ',
      totalAmount: 120,
      pricePerPassenger: 120,
      currency: 'EUR',
      expiresAt: null,
      totalDurationMinutes: 135,
      stops: 0,
      slices: [{
        originCode: origin,
        destinationCode: destination,
        departingAt: `${departingAtLocal}Z`,
        arrivingAt: `${arrivingAtLocal}Z`,
        departingAtLocal,
        arrivingAtLocal,
        durationMinutes: 135,
        stops: 0,
        stopAirports: [],
        segments: [{
          originCode: origin,
          originTimeZone: 'Europe/Istanbul',
          destinationCode: destination,
          destinationTimeZone: 'Europe/Rome',
          departingAt: `${departingAtLocal}Z`,
          arrivingAt: `${arrivingAtLocal}Z`,
          departingAtLocal,
          arrivingAtLocal,
          carrierName: 'ITA Airways',
          carrierCode: 'AZ',
          flightNumber: '123',
          aircraft: null,
        }],
      }],
      conditions: null,
    }],
    page: 0,
    size: 8,
    totalElements: 1,
    totalPages: 1,
    totalUnfiltered: 1,
    currency: 'EUR',
    dataSource: 'MOCK',
    fallbackData: false,
    fetchedAt: null,
    highlights: null,
    facets: null,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderForm(packageId: number | null = null) {
  const onCancel = vi.fn()
  const onSaved = vi.fn()
  render(
    <ToastProvider>
      <AdminPackageForm packageId={packageId} onCancel={onCancel} onSaved={onSaved} />
    </ToastProvider>,
  )
  return { onCancel, onSaved }
}

describe('AdminPackageForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('creates a package with multiple flights, hotels and activities', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const url = new URL(String(input))
      if (url.pathname === '/api/v1/admin/hotels') {
        return Promise.resolve(jsonResponse(storedHotels()))
      }
      if (url.pathname === '/api/v1/hotels/search') {
        return Promise.resolve(jsonResponse({
          content: storedHotels().map((hotel) => ({
            ...hotel,
            offer: { boardType: 'ROOM_ONLY', nightlyAmount: 100, currency: 'EUR', refundable: false },
          })),
          fallbackData: false,
        }))
      }
      if (url.pathname === '/api/v1/admin/activities' && init?.method === 'POST') {
        const activity = JSON.parse(String(init.body))
        return Promise.resolve(jsonResponse({ ...activity, id: activity.name === 'Colosseum tour' ? 9 : 10, active: true }, 201))
      }
      if (url.pathname === '/api/v1/flights/airports') {
        return Promise.resolve(jsonResponse([]))
      }
      if (url.pathname === '/api/v1/flights/search') {
        return Promise.resolve(jsonResponse(flightSearchResult(
          url.searchParams.get('origin') ?? 'IST',
          url.searchParams.get('destination') ?? 'FCO',
          url.searchParams.get('departureDate') ?? '2030-01-15',
        )))
      }
      if (url.pathname === '/api/v1/packages') {
        return Promise.resolve(jsonResponse(packageItem(), 201))
      }
      throw new Error(`Unexpected request: ${url.pathname}`)
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Rome in four days')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '4')
    await user.type(screen.getByRole('spinbutton', { name: /Single adult total \(EUR\)/ }), '612')
    await user.type(screen.getByRole('spinbutton', { name: /Two adults total \(EUR\)/ }), '1000')
    await user.type(screen.getByRole('textbox', { name: 'Description' }), 'Four days in Rome')
    fireEvent.change(screen.getByLabelText(/Departure date 1/), {
      target: { value: '2030-01-15' },
    })
    await user.type(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ }), '20')

    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    fireEvent.change(screen.getByLabelText(/Check-out 1/), { target: { value: '2030-01-18' } })
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    await user.click(within((await screen.findByText(/Hotel del Corso/)).closest('li')!).getByRole('button', { name: 'Select hotel' }))
    await user.click(screen.getByRole('button', { name: 'Add activity' }))
    expect(screen.getByRole('textbox', { name: /Activity name 1/ })).toBeRequired()
    expect(screen.queryByRole('button', { name: 'Choose existing activity' })).not.toBeInTheDocument()
    await user.type(screen.getByRole('textbox', { name: /Activity name 1/ }), 'Colosseum tour')
    await user.type(screen.getByRole('spinbutton', { name: /Day number 1/ }), '2')
    await user.click(screen.getByRole('button', { name: 'Add flight' }))
    await user.type(screen.getByRole('combobox', { name: 'Origin airport 1' }), 'IST')
    await user.type(screen.getByRole('combobox', { name: 'Destination airport 1' }), 'FCO')
    fireEvent.change(screen.getByLabelText('Flight departure date 1'), {
      target: { value: '2030-01-15' },
    })
    await user.click(screen.getByRole('button', { name: 'Search flights' }))
    expect(await screen.findByRole('list', { name: 'Flight search results 1' })).toHaveTextContent('120 EUR per person')
    await user.click(await screen.findByRole('button', { name: 'Select flight' }))
    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    fireEvent.change(screen.getByLabelText(/Check-out 2/), { target: { value: '2030-01-16' } })
    await user.click(screen.getAllByRole('button', { name: 'Search hotels' })[1])
    await user.click(within((await screen.findByText(/Roma Central/)).closest('li')!).getByRole('button', { name: 'Select hotel' }))
    await user.click(screen.getByRole('button', { name: 'Add flight' }))
    await user.type(screen.getByRole('combobox', { name: 'Origin airport 2' }), 'FCO')
    await user.type(screen.getByRole('combobox', { name: 'Destination airport 2' }), 'IST')
    fireEvent.change(screen.getByLabelText('Flight departure date 2'), {
      target: { value: '2030-01-18' },
    })
    await user.click(screen.getAllByRole('button', { name: 'Search flights' })[1])
    await waitFor(() =>
      expect(screen.getAllByRole('button', { name: 'Select flight' })).toHaveLength(1),
    )
    await user.click(screen.getByRole('button', { name: 'Select flight' }))
    await user.click(screen.getByRole('button', { name: 'Add activity' }))
    await user.type(screen.getByRole('textbox', { name: /Activity name 2/ }), 'Food walk')
    await user.type(screen.getByRole('spinbutton', { name: /Day number 2/ }), '3')

    await user.click(screen.getByRole('button', { name: 'Save package' }))

    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const packageRequestCall = fetchMock.mock.calls.find(([input, options]) =>
      new URL(String(input)).pathname === '/api/v1/packages'
      && (options as RequestInit).method === 'POST',
    )
    expect(packageRequestCall).toBeDefined()
    const [url, options] = packageRequestCall as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/packages')
    expect(options.method).toBe('POST')
    expect(JSON.parse(String(options.body))).toEqual({
      title: 'Rome in four days',
      destination: 'Rome',
      description: 'Four days in Rome',
      coverImageUrl: null,
      durationDays: 4,
      pricePerPerson: 612,
      doublePriceTotal: 1000,
      componentCosts: {
        flights: [
          { source: 'MOCK', offerId: 'IST-FCO-2030-01-15', amount: 120, currency: 'EUR' },
          { source: 'MOCK', offerId: 'FCO-IST-2030-01-18', amount: 120, currency: 'EUR' },
        ],
        hotels: [{ hotelId: 7, single: null, doubleOccupancy: null }, { hotelId: 8, single: null, doubleOccupancy: null }],
      },
      currency: 'EUR',
      flightOrigin: 'IST',
      flightDestination: 'FCO',
      airline: 'ITA Airways',
      flights: [
        {
          flightId: null,
          source: 'MOCK',
          offerId: 'IST-FCO-2030-01-15',
          origin: 'IST',
          destination: 'FCO',
          airline: 'ITA Airways',
          flightNumber: 'AZ123',
          departureAt: '2030-01-15T08:30:00',
          arrivalAt: '2030-01-15T10:45:00',
          durationMinutes: 135,
          stops: 0,
          displayOrder: 2,
        },
        {
          flightId: null,
          source: 'MOCK',
          offerId: 'FCO-IST-2030-01-18',
          origin: 'FCO',
          destination: 'IST',
          airline: 'ITA Airways',
          flightNumber: 'AZ123',
          departureAt: '2030-01-18T08:30:00',
          arrivalAt: '2030-01-18T10:45:00',
          durationMinutes: 135,
          stops: 0,
          displayOrder: 4,
        },
      ],
      departures: [{ departureDate: '2030-01-15', capacity: 20 }],
      startingOptions: [],
      hotels: [
        { hotelId: 7, nights: 3, displayOrder: 0, latitude: null, longitude: null, startTime: null },
        { hotelId: 8, nights: 1, displayOrder: 3, latitude: null, longitude: null, startTime: null },
      ],
      activities: [
        { activityId: 9, dayNumber: 2, displayOrder: 1, latitude: null, longitude: null, startTime: null },
        { activityId: 10, dayNumber: 3, displayOrder: 5, latitude: null, longitude: null, startTime: null },
      ],
    })
  }, 20000)

  it('saves separately priced starting flights for two countries on one departure', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const url = new URL(String(input))
      if (url.pathname === '/api/v1/flights/airports') return Promise.resolve(jsonResponse([
        { code: 'JFK', name: 'Kennedy', city: 'New York', countryCode: 'US', timeZone: 'America/New_York' },
        { code: 'SVO', name: 'Sheremetyevo', city: 'Moscow', countryCode: 'RU', timeZone: 'Europe/Moscow' },
      ]))
      if (url.pathname === '/api/v1/flights/search') return Promise.resolve(jsonResponse(flightSearchResult(
        url.searchParams.get('origin') ?? '', url.searchParams.get('destination') ?? '',
        url.searchParams.get('departureDate') ?? '',
      )))
      if (url.pathname === '/api/v1/packages' && init?.method === 'POST') return Promise.resolve(jsonResponse(packageItem(), 201))
      throw new Error(`Unexpected request: ${url.pathname}`)
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()
    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Two origins')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '4')
    for (const [index, country, origin, price, capacity] of [
      [1, 'US', 'JFK', '900', '3'], [2, 'RU', 'SVO', '500', '5'],
    ] as const) {
      await user.click(screen.getByRole('button', { name: 'Add starting point' }))
      await user.selectOptions(screen.getByLabelText(new RegExp(`Starting country ${index}`)), country)
      await screen.findByRole('option', { name: new RegExp(origin) })
      await user.selectOptions(screen.getByLabelText(new RegExp(`Starting airport ${index}`)), origin)
      if (index === 1) {
        fireEvent.change(screen.getByLabelText(/Departure date 1/), { target: { value: '2030-01-15' } })
      }
      expect(screen.getByLabelText(new RegExp(`Starting departure date ${index}`))).toHaveValue('2030-01-15')
      await user.type(screen.getByLabelText(new RegExp(`Single adult total ${index}`)), price)
      await user.type(screen.getByLabelText(new RegExp(`Two adults total ${index}`)), String(Number(price) * 2))
      await user.type(screen.getByLabelText(new RegExp(`Maximum travelers ${index}`)), capacity)
      await user.click(screen.getByRole('button', { name: 'Add flight' }))
      await user.selectOptions(screen.getByLabelText(/Flight type/), screen.getByRole('option', { name: new RegExp(`Starting point:.*${origin}`) }))
      await user.click(screen.getByRole('button', { name: 'Continue' }))
      const row = within(screen.getByRole('heading', { name: `Starting flight ${index}` }).closest('.package-itinerary__item')!)
      await user.type(row.getByLabelText(/Arrival airport/), 'FCO')
      await user.click(row.getByRole('button', { name: 'Search starting flights' }))
      await user.click(await row.findByRole('button', { name: 'Select starting flight' }))
      await user.click(screen.getByRole('button', { name: 'Add flight' }))
      await user.selectOptions(screen.getByLabelText(/Flight type/), screen.getByRole('option', { name: new RegExp(`Return to starting point:.*${origin}`) }))
      await user.click(screen.getByRole('button', { name: 'Continue' }))
      const returnRow = within(screen.getByRole('heading', { name: `Return flight ${index}` }).closest('.package-itinerary__item')!)
      await user.type(returnRow.getByLabelText(/Return departure airport/), 'FCO')
      await user.click(returnRow.getByRole('button', { name: 'Search return flights' }))
      expect(await returnRow.findByRole('list', { name: `Return flight results ${index}` })).toHaveTextContent('120 EUR per person')
      await user.click(returnRow.getByRole('button', { name: 'Select return flight' }))
    }

    await user.click(screen.getByRole('button', { name: 'Add flight' }))
    await user.selectOptions(screen.getByLabelText(/Flight type/), 'itinerary')
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    await user.type(screen.getByRole('combobox', { name: 'Origin airport 1' }), 'FCO')
    await user.type(screen.getByRole('combobox', { name: 'Destination airport 1' }), 'IST')
    fireEvent.change(screen.getByLabelText('Flight departure date 1'), { target: { value: '2030-01-18' } })
    await user.click(screen.getByRole('button', { name: 'Search flights' }))
    await user.click(await screen.findByRole('button', { name: 'Select flight' }))

    const firstReturn = within(screen.getByRole('heading', { name: 'Return flight 1' }).closest('.package-itinerary__item')!)
    await user.click(firstReturn.getByRole('button', { name: 'Remove selected return flight' }))
    await user.click(screen.getByRole('button', { name: 'Save package' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Choose a return flight')
    expect(onSaved).not.toHaveBeenCalled()
    await user.click(firstReturn.getByRole('button', { name: 'Select return flight' }))

    const firstStartingFlight = within(screen.getByRole('heading', { name: 'Starting flight 1' }).closest('.package-itinerary__item')!)
    await user.click(firstStartingFlight.getByRole('button', { name: 'Remove selected flight' }))
    expect(screen.getByText(/Selected: SVO → FCO/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save package' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Choose a flight, price, capacity and valid departure date')
    expect(onSaved).not.toHaveBeenCalled()
    await user.click(firstStartingFlight.getByRole('button', { name: 'Select starting flight' }))
    expect(screen.getAllByText('1 adult total: EUR 360.00')).toHaveLength(2)
    expect(screen.getAllByText('2 adults total: EUR 720.00')).toHaveLength(2)

    await user.click(screen.getByRole('button', { name: 'Save package' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const request = fetchMock.mock.calls.find(([input, init]) =>
      new URL(String(input)).pathname === '/api/v1/packages' && init?.method === 'POST')
    expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({
      pricePerPerson: 500,
      departures: [{ departureDate: '2030-01-15', capacity: 8 }],
      startingOptions: [
        { departureDate: '2030-01-15', capacity: 3, pricePerPerson: 900, flight: { origin: 'JFK', destination: 'FCO' },
          returnFlight: { origin: 'FCO', destination: 'JFK', departureAt: '2030-01-18T08:30:00' } },
        { departureDate: '2030-01-15', capacity: 5, pricePerPerson: 500, flight: { origin: 'SVO', destination: 'FCO' },
          returnFlight: { origin: 'FCO', destination: 'SVO', departureAt: '2030-01-18T08:30:00' } },
      ],
      flights: [{ origin: 'FCO', destination: 'IST' }],
    })
    expect(screen.queryByRole('heading', { name: 'Starting flights' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add departure' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText(/Departure date 1/), { target: { value: '2030-01-16' } })
    expect(screen.getByLabelText(/Starting departure date 1/)).toHaveValue('2030-01-16')
    expect(screen.getByLabelText(/Starting departure date 2/)).toHaveValue('2030-01-16')
    expect(screen.queryByText(/Selected: JFK → FCO/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Selected: SVO → FCO/)).not.toBeInTheDocument()
  }, 15000)

  it('keeps multiple dates for an existing starting airport and places capacities at the end', async () => {
    const option = (date: string, key: string) => ({
      key, countryCode: 'US', departureDate: date, capacity: 3, pricePerPerson: 900,
      flight: { origin: 'JFK', destination: 'FCO', source: 'MOCK', offerId: key,
        flightNumber: 'AZ123', departureAt: `${date}T08:30:00` },
    })
    const existing = packageItem({
      flights: [], hotels: [], activities: [],
      departures: [{ departureDate: '2030-01-15', capacity: 3 }, { departureDate: '2030-01-20', capacity: 3 }],
      startingOptions: [option('2030-01-15', 'first'), option('2030-01-20', 'second')],
    })
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const path = new URL(String(input)).pathname
      if (path === '/api/v1/packages/12/component-costs') return Promise.resolve(jsonResponse(null))
      if (path === '/api/v1/packages/12' && init?.method === 'PUT') return Promise.resolve(jsonResponse(existing))
      if (path === '/api/v1/packages/12') return Promise.resolve(jsonResponse(existing))
      if (path === '/api/v1/flights/airports') return Promise.resolve(jsonResponse([
        { code: 'JFK', name: 'Kennedy', city: 'New York', countryCode: 'US', timeZone: 'America/New_York' },
      ]))
      throw new Error(`Unexpected request: ${path}`)
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm(12)

    await screen.findByLabelText(/Starting country 1/)
    expect(screen.queryByLabelText(/Starting country 2/)).not.toBeInTheDocument()
    expect(screen.getAllByText(/Selected: JFK → FCO/)).toHaveLength(2)
    expect(screen.getByLabelText(/Starting departure date 1/)).toHaveValue('2030-01-15')
    expect(screen.getByLabelText(/Starting departure date 2/)).toHaveValue('2030-01-20')
    expect(screen.getByLabelText(/Maximum travelers 1/)).toHaveValue(3)
    expect(screen.getByLabelText(/Maximum travelers 2/)).toHaveValue(3)
    const startingPoints = screen.getByRole('heading', { name: 'Starting points' })
    const itinerary = screen.getByRole('heading', { name: 'Package itinerary' })
    const capacities = screen.getByRole('heading', { name: 'Starting point prices and capacity' })
    expect(startingPoints.compareDocumentPosition(itinerary) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(itinerary.compareDocumentPosition(capacities) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const update = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(JSON.parse(String(update?.[1]?.body)).startingOptions).toMatchObject([
      { key: 'first', departureDate: '2030-01-15', flight: { offerId: 'first' } },
      { key: 'second', departureDate: '2030-01-20', flight: { offerId: 'second' } },
    ])
  })

  it('keeps nights and stay dates in sync and validates hotel searches', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    renderForm()

    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    const city = screen.getByRole('textbox', { name: /Hotel city 1/ })
    const checkIn = screen.getByLabelText(/Check-in 1/)
    const checkOut = screen.getByLabelText(/Check-out 1/)
    const nights = screen.getByRole('spinbutton', { name: /Nights 1/ })
    expect(city).toBeRequired()
    expect(checkIn).toBeRequired()
    expect(checkOut).toBeRequired()
    expect(nights).toBeRequired()
    expect(nights).not.toHaveAttribute('readonly')

    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a hotel city')
    expect(fetchMock).not.toHaveBeenCalled()

    await user.type(city, 'Rome')
    fireEvent.change(checkIn, { target: { value: '2030-01-15' } })
    fireEvent.change(checkOut, { target: { value: '2030-01-15' } })
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    expect(screen.getByRole('alert')).toHaveTextContent('check-out date after check-in')
    expect(fetchMock).not.toHaveBeenCalled()

    fireEvent.change(checkOut, { target: { value: '2030-01-18' } })
    expect(nights).toHaveValue(3)
    await user.clear(nights)
    expect(checkOut).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a whole number of nights')
    expect(fetchMock).not.toHaveBeenCalled()
    fireEvent.change(nights, { target: { value: '32768' } })
    expect(checkOut).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a whole number of nights')
    await user.clear(nights)
    await user.type(nights, '4')
    expect(checkOut).toHaveValue('2030-01-19')
    fireEvent.change(checkIn, { target: { value: '2030-01-31' } })
    expect(checkOut).toHaveValue('2030-02-04')
    fireEvent.change(checkOut, { target: { value: '2030-02-05' } })
    expect(nights).toHaveValue(5)
  })

  it('searches New York with the inferred country code and displays hotels', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
      const url = new URL(String(input))
      if (url.pathname !== '/api/v1/hotels/search') throw new Error(`Unexpected request: ${url.pathname}`)
      const content = url.searchParams.get('countryCode') === 'US' ? [{
        hotelId: 7, source: 'MOCK', externalId: 'ny-hotel', name: 'New York Hotel', city: 'New York',
        offer: { totalAmount: 200, nightlyAmount: 100, currency: 'EUR' },
      }] : []
      return Promise.resolve(jsonResponse({ content, totalPages: 1, fallbackData: false }))
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    renderForm()

    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    await user.type(screen.getByRole('textbox', { name: /Hotel city 1/ }), 'New York')
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    const results = await screen.findByRole('list', { name: 'Hotel search results 1' })
    expect(results).toHaveTextContent('New York Hotel')
    expect(new URL(String(fetchMock.mock.calls[0][0])).searchParams.get('countryCode')).toBe('US')
    await user.click(within(results).getByRole('button', { name: 'Select hotel' }))
    expect(screen.getByText(/Selected: New York Hotel/)).toBeInTheDocument()
  })

  it('shows hotel search validation details without claiming there were no results', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(
      jsonResponse({ city: 'The provider could not search this city' }, 400, 'Validation failed for one or more fields'),
    ))
    const user = userEvent.setup()
    renderForm()

    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    await user.type(screen.getByRole('textbox', { name: /Hotel city 1/ }), 'New York')
    await user.click(screen.getByRole('button', { name: 'Search for 1 adult' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The provider could not search this city')
    expect(screen.queryByText('No hotels found for this stay.')).not.toBeInTheDocument()
  })

  it('stores a searched hotel before adding its generated local ID to the package', async () => {
    const newHotel = {
      hotelId: null,
      source: 'MOCK',
      externalId: 'rome-provider-1',
      name: 'Provider Rome Hotel',
      city: 'Rome',
      countryCode: 'IT',
      address: null,
      stars: 4,
      priceLevel: 3,
      mainPhotoUrl: null,
      thumbnailUrl: null,
      ourRating: { average: null, count: 0 },
      providerRating: null,
      providerReviewCount: null,
      amenities: [],
      offer: {
        offerId: 'room-offer',
        roomName: 'Double',
        boardType: 'ROOM_ONLY',
        nightlyAmount: 100,
        totalAmount: 200,
        currency: 'EUR',
        refundable: false,
      },
    }
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, options?: RequestInit) => {
      const url = new URL(String(input))
      if (url.pathname === '/api/v1/admin/hotels' && options?.method !== 'POST') {
        return Promise.resolve(jsonResponse([]))
      }
      if (url.pathname === '/api/v1/hotels/search') {
        return Promise.resolve(jsonResponse({
          content: [{ ...newHotel, offer: { ...newHotel.offer,
            totalAmount: url.searchParams.get('adults') === '1' ? 100 : 200 } }],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 2,
          nights: 2,
          fallbackData: false,
        }))
      }
      if (url.pathname === '/api/v1/admin/hotels/select') {
        return Promise.resolve(jsonResponse({ ...newHotel, hotelId: 77 }, 201))
      }
      if (url.pathname === '/api/v1/admin/uploads') {
        return Promise.resolve(jsonResponse({ url: '/uploads/package.jpg' }))
      }
      if (url.pathname === '/api/v1/packages') {
        return Promise.resolve(jsonResponse(packageItem(), 201))
      }
      throw new Error(`Unexpected request: ${url.pathname}`)
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Rome stay')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '3')
    await user.type(screen.getByRole('spinbutton', { name: /Single adult total \(EUR\)/ }), '500')
    await user.type(screen.getByRole('spinbutton', { name: /Two adults total \(EUR\)/ }), '1000')
    await user.upload(screen.getByLabelText('Upload package picture'), new File(['image'], 'cover.png', { type: 'image/png' }))
    expect(await screen.findByAltText('Package picture preview')).toHaveAttribute('src', expect.stringContaining('/uploads/package.jpg'))
    fireEvent.change(screen.getByLabelText(/Departure date 1/), {
      target: { value: '2030-01-15' },
    })
    await user.type(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ }), '10')
    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    expect(screen.getByRole('textbox', { name: /Hotel city 1/ })).toHaveValue('Rome')
    expect(screen.queryByText('Choose a saved hotel')).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText(/Check-in 1/), { target: { value: '2030-01-15' } })
    fireEvent.change(screen.getByLabelText(/Check-out 1/), { target: { value: '2030-01-18' } })
    expect(screen.getByRole('spinbutton', { name: /Nights 1/ })).toHaveValue(3)
    fireEvent.change(screen.getByLabelText(/Check-out 1/), { target: { value: '2030-01-17' } })
    await user.click(screen.getByRole('button', { name: 'Decrease Adults 1' }))
    await user.click(await screen.findByRole('button', { name: 'Search for 1 adult' }))
    expect(await screen.findByRole('list', { name: 'Hotel search results 1' })).toHaveTextContent('Provider Rome Hotel')
    expect(screen.getByRole('list', { name: 'Hotel search results 1' })).toHaveTextContent('100 EUR total · 100 EUR per night')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.click(await screen.findByRole('button', { name: 'Add and select' }))

    expect(await screen.findByText(/Selected: Provider Rome Hotel/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Increase Adults 1' }))
    await user.click(screen.getByRole('button', { name: 'Search for 2 adults' }))
    await user.click(await screen.findByRole('button', { name: 'Add and select' }))
    expect(screen.getByText(/1 adult hotel selected: Provider Rome Hotel · 100 EUR/)).toBeInTheDocument()
    expect(screen.getByText(/2 adult hotel selected: Provider Rome Hotel · 200 EUR/)).toBeInTheDocument()
    expect(screen.getByText('1 adult total: EUR 100.00')).toBeInTheDocument()
    expect(screen.getByText('2 adults total: EUR 200.00')).toBeInTheDocument()
    expect(screen.getByText('Hotel Provider Rome Hotel (1 adult): EUR 100.00')).toBeInTheDocument()
    expect(screen.getByText('Hotel Provider Rome Hotel (2 adults): EUR 200.00')).toBeInTheDocument()
    const hotelSearchCall = fetchMock.mock.calls.find(([input]) =>
      new URL(String(input)).pathname === '/api/v1/hotels/search',
    )
    expect(hotelSearchCall).toBeDefined()
    expect(new URL(String(hotelSearchCall?.[0])).searchParams.get('city')).toBe('Rome')
    expect(new URL(String(hotelSearchCall?.[0])).searchParams.get('countryCode')).toBe('IT')
    const selectionCall = fetchMock.mock.calls.find(([input]) =>
      new URL(String(input)).pathname === '/api/v1/admin/hotels/select',
    )
    expect(selectionCall).toBeDefined()
    expect(JSON.parse(String((selectionCall?.[1] as RequestInit).body))).toEqual({
      source: 'MOCK',
      externalId: 'rome-provider-1',
      search: {
        city: 'Rome',
        countryCode: 'IT',
        checkIn: '2030-01-15',
        checkOut: '2030-01-17',
        adults: 1,
        rooms: 1,
        currency: 'EUR',
        sort: 'PRICE_ASC',
        page: 1,
        size: 10,
      },
    })
    await user.click(screen.getByRole('button', { name: 'Save package' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const packageCall = fetchMock.mock.calls.find(([input]) =>
      new URL(String(input)).pathname === '/api/v1/packages',
    )
    expect(JSON.parse(String((packageCall?.[1] as RequestInit).body)).hotels).toEqual([
      { hotelId: 77, nights: 2, displayOrder: 0, latitude: null, longitude: null, startTime: null },
    ])
    expect(JSON.parse(String((packageCall?.[1] as RequestInit).body)).componentCosts.hotels).toEqual([{
      hotelId: 77,
      single: { amount: 100, currency: 'EUR', checkIn: '2030-01-15', checkOut: '2030-01-17', rooms: 1 },
      doubleOccupancy: { amount: 200, currency: 'EUR', checkIn: '2030-01-15', checkOut: '2030-01-17', rooms: 1 },
    }])
    expect(JSON.parse(String((packageCall?.[1] as RequestInit).body)).coverImageUrl).toBe('/uploads/package.jpg')
    fireEvent.change(screen.getByRole('spinbutton', { name: /Nights 1/ }), { target: { value: '4' } })
    expect(screen.getByLabelText(/Check-out 1/)).toHaveValue('2030-01-19')
    expect(screen.getByText(/1 adult: not selected.*2 adults: not selected/)).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Hotel search results 1' })).not.toBeInTheDocument()
  })

  it('loads and updates an existing package using its id and currency', async () => {
    const savedOrder = packageItem({
      flights: [{ origin: 'IST', destination: 'FCO', airline: 'ITA Airways',
        source: 'MOCK', offerId: 'flight-1', displayOrder: 2 }],
      hotels: [{ hotelId: 7, nights: 3, displayOrder: 0 }],
      activities: [{ activityId: 9, name: 'Colosseum tour', city: 'Rome', durationMinutes: 90,
        price: 20, currency: 'EUR', dayNumber: 2, displayOrder: 1 }],
    })
    const fetchMock = vi.fn().mockImplementation(
      (input: RequestInfo | URL, options?: RequestInit) => {
        const url = new URL(String(input))
        if (url.pathname === '/api/v1/packages/12/component-costs') return Promise.resolve(jsonResponse({
          flights: [{ source: 'MOCK', offerId: 'flight-1', amount: 50, currency: 'USD' }],
          hotels: [{ hotelId: 7,
            single: { amount: 100, currency: 'EUR', checkIn: '2030-01-15', checkOut: '2030-01-18', rooms: 1 },
            doubleOccupancy: { amount: 200, currency: 'EUR', checkIn: '2030-01-15', checkOut: '2030-01-18', rooms: 1 },
          }],
        }))
        if (url.pathname === '/api/v1/packages/12' && options?.method === 'PUT') {
          return Promise.resolve(jsonResponse(packageItem({ title: 'Rome revised' })))
        }
        if (url.pathname === '/api/v1/packages/12') {
          return Promise.resolve(jsonResponse(savedOrder))
        }
        if (url.pathname === '/api/v1/admin/hotels') {
          return Promise.resolve(jsonResponse(storedHotels()))
        }
        if (url.pathname === '/api/v1/flights/airports') {
          return Promise.resolve(jsonResponse([]))
        }
        throw new Error(`Unexpected request: ${url.pathname}`)
      },
    )
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm(12)

    const title = await screen.findByRole('textbox', { name: /Package name/ })
    expect(title).toHaveValue('Rome in four days')
    expect(screen.getByRole('spinbutton', { name: /Single adult total \(USD\)/ })).toHaveValue(612)
    expect(screen.getByRole('spinbutton', { name: /Two adults total \(USD\)/ })).toHaveValue(1224)
    expect(screen.getByText('1 adult total: EUR 120.00 + USD 50.00')).toBeInTheDocument()
    expect(screen.getByText('2 adults total: EUR 240.00 + USD 100.00')).toBeInTheDocument()
    expect(screen.getByLabelText(/Departure date 1/)).toHaveValue('2030-01-15')
    expect(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ })).toHaveValue(20)

    const itinerary = screen.getByRole('region', { name: 'Package itinerary' })
    const activityName = within(itinerary).getByRole('textbox', { name: /Activity name 1/ })
    expect(activityName).toHaveValue('Colosseum tour')
    await user.clear(activityName)
    await user.type(activityName, 'Colosseum tour')
    expect(within(itinerary).getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent))
      .toEqual(['1. Hotel 1', '2. Activity 1', '3. Flight 1'])
    await user.click(within(itinerary).getByRole('button', { name: 'Move flight 1 up' }))
    expect(within(itinerary).getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent))
      .toEqual(['1. Hotel 1', '2. Flight 1', '3. Activity 1'])

    await user.clear(title)
    await user.type(title, 'Rome revised')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    expect(new URL(fetchMock.mock.calls[0][0] as string).pathname).toBe('/api/v1/packages/12')
    const updateCall = fetchMock.mock.calls.find(([input, options]) =>
      new URL(String(input)).pathname === '/api/v1/packages/12'
      && (options as RequestInit).method === 'PUT',
    )
    expect(updateCall).toBeDefined()
    const [url, options] = updateCall as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/packages/12')
    expect(options.method).toBe('PUT')
    expect(JSON.parse(String(options.body))).toMatchObject({
      title: 'Rome revised',
      currency: 'USD',
      flights: [{
        flightId: null,
        origin: 'IST',
        destination: 'FCO',
        airline: 'ITA Airways',
        displayOrder: 1,
      }],
      departures: [{ departureDate: '2030-01-15', capacity: 20 }],
      hotels: [{ hotelId: 7, nights: 3, displayOrder: 0 }],
      activities: [{ activityId: 9, dayNumber: 2, displayOrder: 2 }],
      componentCosts: {
        flights: [{ source: 'MOCK', offerId: 'flight-1', amount: 50, currency: 'USD' }],
        hotels: [{ hotelId: 7, single: { amount: 100 }, doubleOccupancy: { amount: 200 } }],
      },
    })
    expect(fetchMock.mock.calls.some(([input]) => new URL(String(input)).pathname === '/api/v1/admin/activities')).toBe(false)
  })

  it('creates a separate activity when editing saved activity details', async () => {
    const saved = packageItem({
      flights: [], hotels: [],
      activities: [{ activityId: 9, name: 'Old tour', city: 'Rome', durationMinutes: 90,
        price: 20, currency: 'EUR', dayNumber: 2 }],
    })
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      const path = new URL(String(input)).pathname
      if (path === '/api/v1/packages/12/component-costs') return Promise.resolve(jsonResponse(null))
      if (path === '/api/v1/packages/12') return Promise.resolve(jsonResponse(saved))
      if (path === '/api/v1/admin/activities' && init?.method === 'POST') {
        return Promise.resolve(jsonResponse({ id: 10 }, 201))
      }
      throw new Error(`Unexpected request: ${path}`)
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm(12)
    const name = await screen.findByRole('textbox', { name: /Activity name 1/ })
    expect(name).toHaveValue('Old tour')
    expect(screen.getByLabelText(/Activity city 1/)).toHaveValue('Rome')
    expect(screen.getByLabelText(/Duration in minutes 1/)).toHaveValue(90)
    expect(screen.queryByRole('button', { name: 'Choose existing activity' })).not.toBeInTheDocument()
    await user.clear(name)
    await user.type(name, 'New tour')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const created = fetchMock.mock.calls.find(([input]) => new URL(String(input)).pathname === '/api/v1/admin/activities')
    expect(JSON.parse(String(created?.[1]?.body))).toMatchObject({
      name: 'New tour', city: 'Rome', durationMinutes: 90, price: 20, currency: 'EUR',
    })
    const update = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(JSON.parse(String(update?.[1]?.body)).activities).toMatchObject([{ activityId: 10, dayNumber: 2 }])
  })

  it('keeps the place and the optional time of a stop and sends them back', async () => {
    const saved = packageItem({
      flights: [],
      hotels: [{ hotelId: 7, nights: 3, displayOrder: 0, latitude: 41.0082, longitude: 28.9784 }],
      activities: [{ activityId: 9, dayNumber: 2, displayOrder: 1, startTime: '12:30' }],
    })
    const fetchMock = vi.fn().mockImplementation(
      (input: RequestInfo | URL, options?: RequestInit) => {
        const url = new URL(String(input))
        if (url.pathname === '/api/v1/packages/12/component-costs') return Promise.resolve(jsonResponse(null))
        if (url.pathname === '/api/v1/packages/12' && options?.method === 'PUT') {
          return Promise.resolve(jsonResponse(saved))
        }
        if (url.pathname === '/api/v1/packages/12') return Promise.resolve(jsonResponse(saved))
        if (url.pathname === '/api/v1/admin/hotels') return Promise.resolve(jsonResponse(storedHotels()))
        if (url.pathname === '/api/v1/flights/airports') return Promise.resolve(jsonResponse([]))
        throw new Error(`Unexpected request: ${url.pathname}`)
      },
    )
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm(12)

    expect(await screen.findByRole('textbox', { name: /^Hotel latitude 1/ })).toHaveValue('41.0082')
    expect(screen.getByLabelText(/^Activity time 1/)).toHaveValue('12:30')

    await user.type(screen.getByRole('textbox', { name: /^Activity latitude 1/ }), '40.99')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    expect(await screen.findByText(/give both numbers or leave both empty/)).toBeInTheDocument()
    expect(onSaved).not.toHaveBeenCalled()

    await user.type(screen.getByRole('textbox', { name: /^Activity longitude 1/ }), '29.01')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())

    const put = fetchMock.mock.calls.find(([, options]) => (options as RequestInit | undefined)?.method === 'PUT')
    const body = JSON.parse(String((put?.[1] as RequestInit).body))
    expect(body.hotels[0]).toMatchObject({ latitude: 41.0082, longitude: 28.9784, startTime: null })
    expect(body.activities[0]).toMatchObject({ latitude: 40.99, longitude: 29.01, startTime: '12:30' })
  })

  it('does not send a request when required package fields are empty', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(storedHotels()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.click(screen.getByRole('button', { name: 'Save package' }))

    expect(fetchMock.mock.calls.some(([input, options]) =>
      new URL(String(input)).pathname === '/api/v1/packages'
      && (options as RequestInit).method === 'POST',
    )).toBe(false)
    expect(onSaved).not.toHaveBeenCalled()
  })

  it('shows backend save errors without closing the form', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(null, 400, 'Package title is already in use'))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Rome in four days')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '4')
    await user.type(screen.getByRole('spinbutton', { name: /Single adult total \(EUR\)/ }), '612')
    await user.type(screen.getByRole('spinbutton', { name: /Two adults total \(EUR\)/ }), '1000')
    fireEvent.change(screen.getByLabelText(/Departure date 1/), {
      target: { value: '2030-01-15' },
    })
    await user.type(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ }), '20')
    await user.click(screen.getByRole('button', { name: 'Save package' }))

    expect(await screen.findByText('Package title is already in use')).toBeInTheDocument()
    expect(onSaved).not.toHaveBeenCalled()
  })
})
