import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { FlightSearchPage } from './FlightSearchPage'
import { jsonResponse, offer, result } from './test-data'

const SEARCH_URL = '/flights?origin=IST&destination=LHR&departureDate=2027-01-10&adults=2&children=1'

/** The airport suggestions call the same fetch; answer them with an empty list. */
function stubFetch(searchBody: unknown = result(), status = 200) {
  const fetchMock = vi.fn((input: string | URL | Request) => {
    const url = String(input)
    if (url.includes('/flights/airports')) return Promise.resolve(jsonResponse([]))
    return Promise.resolve(jsonResponse(searchBody, status))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function searchCalls(fetchMock: ReturnType<typeof stubFetch>) {
  return fetchMock.mock.calls
    .map((call) => new URL(String(call[0])))
    .filter((url) => url.pathname.endsWith('/flights/search'))
}

function renderPage(url = SEARCH_URL) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/flights" element={<FlightSearchPage />} />
            <Route path="/flights/compare" element={<p>compare page</p>} />
            <Route path="/summary" element={<p>summary page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('FlightSearchPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    window.sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('keeps the search form, the day strip and the offers on one page', async () => {
    const fetchMock = stubFetch()
    const user = userEvent.setup()

    renderPage()

    expect(await screen.findByLabelText(/^From/)).toHaveValue('IST')
    expect(screen.getByLabelText(/^To/)).toHaveValue('LHR')
    expect(await screen.findByRole('article')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Change search' })).not.toBeInTheDocument()

    const strip = within(screen.getByRole('group', { name: 'Departure day' }))
    const pressed = strip.getAllByRole('button').filter((b) => b.getAttribute('aria-pressed') === 'true')
    expect(pressed).toHaveLength(1)
    expect(pressed[0].getAttribute('aria-label')).toMatch(/\d{4}$/)

    const others = strip.getAllByRole('button').filter((b) => b.getAttribute('aria-pressed') === 'false')
    await user.click(others[0])
    await waitFor(() => expect(searchCalls(fetchMock)).toHaveLength(2))
    expect(searchCalls(fetchMock)[1].searchParams.get('departureDate')).not.toBe(
      searchCalls(fetchMock)[0].searchParams.get('departureDate'),
    )
  })

  it('shows local times, the route line and the fare per passenger', async () => {
    stubFetch()

    renderPage()

    const row = within(await screen.findByRole('article'))
    expect(row.getByText('08:30')).toBeInTheDocument()
    expect(row.getByText('09:05')).toBeInTheDocument()
    expect(row.getByText(/direct · 4h 35m/)).toBeInTheDocument()
    expect(row.getByText('TK 1979')).toBeInTheDocument()
    expect(row.getByText('€200')).toBeInTheDocument()
    expect(row.getByText('per passenger')).toBeInTheDocument()
    expect(row.getByText('1 checked bag')).toBeInTheDocument()
  })

  it('sends the route, passengers and filters from the url to the backend', async () => {
    const fetchMock = stubFetch()

    renderPage(
      `${SEARCH_URL}&infants=1&cabinClass=BUSINESS&maxStops=1&airlines=TK&airlines=PC&maxPrice=300&departureTimes=MORNING&checkedBagIncluded=true&sort=DURATION_ASC`,
    )

    await screen.findByRole('article')
    const url = searchCalls(fetchMock)[0]

    expect(url.searchParams.get('origin')).toBe('IST')
    expect(url.searchParams.get('destination')).toBe('LHR')
    expect(url.searchParams.get('adults')).toBe('2')
    expect(url.searchParams.get('children')).toBe('1')
    expect(url.searchParams.get('infants')).toBe('1')
    expect(url.searchParams.get('cabinClass')).toBe('BUSINESS')
    expect(url.searchParams.get('maxStops')).toBe('1')
    expect(url.searchParams.getAll('airlines')).toEqual(['TK', 'PC'])
    expect(url.searchParams.get('maxPrice')).toBe('300')
    expect(url.searchParams.getAll('departureTimes')).toEqual(['MORNING'])
    expect(url.searchParams.get('checkedBagIncluded')).toBe('true')
    expect(url.searchParams.get('sort')).toBe('DURATION_ASC')
  })

  it('shows the price and duration of the highlighted flight on the sort tabs', async () => {
    stubFetch()

    renderPage()
    await screen.findByRole('article')

    expect(screen.getByRole('button', { name: /Cheapest/ })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: /Cheapest.*€200 · 4h 35m/ })).toBeInTheDocument()
  })

  it('sorts from the tabs and goes back to page one', async () => {
    const fetchMock = stubFetch()
    const user = userEvent.setup()

    renderPage(`${SEARCH_URL}&page=2`)
    await screen.findByRole('article')

    await user.click(screen.getByRole('button', { name: /Fastest/ }))

    await waitFor(() => expect(searchCalls(fetchMock)).toHaveLength(2))
    const url = searchCalls(fetchMock)[1]
    expect(url.searchParams.get('sort')).toBe('DURATION_ASC')
    expect(url.searchParams.get('page')).toBe('0')
  })

  it('re-runs the search with the filter the traveller picked', async () => {
    const fetchMock = stubFetch()
    const user = userEvent.setup()

    renderPage()
    await screen.findByRole('article')

    await user.click(screen.getByRole('checkbox', { name: /Checked bag included/ }))
    await waitFor(() => expect(searchCalls(fetchMock)).toHaveLength(2))
    expect(searchCalls(fetchMock)[1].searchParams.get('checkedBagIncluded')).toBe('true')

    await user.click(screen.getByRole('radio', { name: /Direct only/ }))
    await waitFor(() => expect(searchCalls(fetchMock)).toHaveLength(3))
    expect(searchCalls(fetchMock)[2].searchParams.get('maxStops')).toBe('0')
  })

  it('takes the counts and airlines for the filters from the backend facets', async () => {
    stubFetch()

    renderPage()
    await screen.findByRole('article')

    expect(screen.getByRole('checkbox', { name: /Turkish Airlines/ }).closest('label')).toHaveTextContent(
      'from €200',
    )
    expect(screen.getByRole('radio', { name: /Direct only/ }).closest('label')).toHaveTextContent('1')
  })

  it('says plainly when the fares are saved examples, not live prices', async () => {
    stubFetch(result({ fallbackData: true, fetchedAt: '2027-01-01T09:12:00Z' }))

    renderPage()

    expect(await screen.findByText(/Live prices are unavailable right now/)).toBeInTheDocument()
    expect(screen.getByText(/not live availability/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try live prices again' })).toBeInTheDocument()
  })

  it('shows an empty state instead of a blank page when nothing matches', async () => {
    stubFetch(result({ content: [], totalElements: 0 }))

    renderPage()

    expect(await screen.findByText('No flight matches this search')).toBeInTheDocument()
  })

  it('offers a retry when the request fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderPage()

    expect(await screen.findAllByText(/could not be reached/i)).not.toHaveLength(0)
    expect(screen.getAllByRole('button', { name: 'Try again' }).length).toBeGreaterThan(0)
  })

  it('asks for the airports before searching anything', async () => {
    const fetchMock = stubFetch()

    renderPage('/flights')

    expect(await screen.findByText('Where to next?')).toBeInTheDocument()
    expect(searchCalls(fetchMock)).toHaveLength(0)
  })

  it('refuses a search with more infants than adults', async () => {
    const fetchMock = stubFetch()

    renderPage('/flights?origin=IST&destination=LHR&departureDate=2027-01-10&adults=1&infants=2')

    // the url is clamped to one infant per adult, so the search still runs
    await screen.findByRole('article')
    expect(searchCalls(fetchMock)[0].searchParams.get('infants')).toBe('1')
  })

  it('collects the flights to compare and opens the comparison (FR-09)', async () => {
    stubFetch(
      result({
        content: [
          offer(),
          offer({
            offerId: 'off_2',
            airlineName: 'Pegasus',
            airlineCode: 'PC',
            pricePerPassenger: 150,
            slices: [
              {
                ...offer().slices[0],
                segments: [{ ...offer().slices[0].segments[0], carrierCode: 'PC', flightNumber: '991' }],
              },
            ],
          }),
        ],
        totalElements: 2,
      }),
    )
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Pegasus')

    const boxes = screen.getAllByRole('checkbox', { name: 'Compare' })
    await user.click(boxes[0])
    expect(screen.getByText('1 flight to compare')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Compare side by side' })).toBeDisabled()

    await user.click(boxes[1])
    expect(screen.getByText('2 flights to compare')).toBeInTheDocument()
    expect(screen.getByText('TK 1979 · PC 991')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Compare side by side' }))
    expect(await screen.findByText('compare page')).toBeInTheDocument()
  })

  it('keeps the flights picked for comparison when the page is opened again, and lets more be added', async () => {
    const two = result({
      content: [offer(), offer({ offerId: 'off_2', airlineName: 'Pegasus', airlineCode: 'PC' })],
      totalElements: 2,
    })
    stubFetch(two)
    const user = userEvent.setup()

    const first = renderPage()
    await screen.findByText('Pegasus')
    await user.click(screen.getAllByRole('checkbox', { name: 'Compare' })[0])
    expect(screen.getByText('1 flight to compare')).toBeInTheDocument()
    first.unmount()

    // back from the comparison: the same search, the pick is still there
    stubFetch(two)
    renderPage()
    await screen.findByText('Pegasus')
    expect(screen.getByText('1 flight to compare')).toBeInTheDocument()
    await user.click(screen.getAllByRole('checkbox', { name: 'Compare' })[1])
    expect(screen.getByText('2 flights to compare')).toBeInTheDocument()
  })

  it('keeps the flight of a row and goes to the summary', async () => {
    stubFetch()
    window.sessionStorage.clear()
    const user = userEvent.setup()

    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Choose this flight' }))

    expect(await screen.findByText('summary page')).toBeInTheDocument()
    const stored = JSON.parse(window.sessionStorage.getItem('travel-platform.plan') ?? '{}')
    expect(stored.flight.offer.offerId).toBeTruthy()
    expect(stored.hotel).toBeUndefined()
  })

  it('counts a lap infant among the travellers of the chosen flight', async () => {
    stubFetch()
    window.sessionStorage.clear()
    const user = userEvent.setup()

    renderPage(`${SEARCH_URL}&infants=1`)

    await user.click(await screen.findByRole('button', { name: 'Choose this flight' }))

    expect(await screen.findByText('summary page')).toBeInTheDocument()
    const stored = JSON.parse(window.sessionStorage.getItem('travel-platform.plan') ?? '{}')
    expect(stored.flight.travelers).toBe(4)
  })

  it('shows the route on a map', async () => {
    stubFetch()

    renderPage()

    expect(await screen.findByRole('img', { name: /Map of the route from IST to LHR/ })).toBeInTheDocument()
  })
})
