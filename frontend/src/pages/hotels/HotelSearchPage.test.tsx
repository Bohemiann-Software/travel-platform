import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { HotelSearchPage } from './HotelSearchPage'
import type { HotelSearchResult, HotelSummary } from '../../api/hotels'

function hotel(overrides: Partial<HotelSummary> = {}): HotelSummary {
  return {
    hotelId: null,
    source: 'MOCK',
    externalId: 'lp1',
    name: 'Bosphorus Palace Hotel',
    city: 'Istanbul',
    countryCode: 'TR',
    address: 'Sahil Yolu 1',
    stars: 5,
    priceLevel: 2,
    mainPhotoUrl: null,
    thumbnailUrl: null,
    ourRating: { average: null, count: 0 },
    providerRating: 9.1,
    providerReviewCount: 1204,
    amenities: ['WIFI', 'POOL', 'SPA'],
    offer: {
      offerId: 'offer-1',
      roomName: 'Standard Double Room',
      boardType: 'BREAKFAST',
      boardName: 'Breakfast Included',
      maxOccupancy: 2,
      nightlyAmount: 128.4,
      totalAmount: 256.8,
      currency: 'EUR',
      refundable: true,
      freeCancellationUntil: '2026-12-18T12:00:00Z',
    },
    ...overrides,
  }
}

function result(overrides: Partial<HotelSearchResult> = {}): HotelSearchResult {
  return {
    content: [hotel()],
    page: 0,
    size: 10,
    totalElements: 1,
    totalPages: 1,
    nights: 2,
    fallbackData: false,
    ...overrides,
  }
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: status < 400, message: 'Success', data: body }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const SEARCH_URL = '/hotels?city=Istanbul&checkIn=2026-12-20&checkOut=2026-12-22&adults=2'

function renderPage(url = SEARCH_URL) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/hotels" element={<HotelSearchPage />} />
            <Route path="/hotels/compare" element={<p>compare page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('HotelSearchPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('collapses the search into the stay bar, as the design flow does', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result())))
    const user = userEvent.setup()

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Istanbul' })).toBeInTheDocument()
    expect(screen.getByText(/2 nights · 2 adults/)).toBeInTheDocument()
    // the form stays out of the way until the traveller asks for it
    expect(screen.queryByLabelText(/City/)).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Change search' }))
    expect(screen.getByLabelText(/City/)).toHaveValue('Istanbul')
  })

  it('shows a stay row with its rating, board and nightly price', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result())))

    renderPage()

    const row = within(await screen.findByRole('article'))
    expect(row.getByRole('link', { name: 'Bosphorus Palace Hotel' })).toBeInTheDocument()
    expect(row.getByText(/Sahil Yolu 1 · Istanbul · 5 stars/)).toBeInTheDocument()
    expect(row.getByText(/9\.1/)).toBeInTheDocument()
    expect(row.getByText(/external/)).toBeInTheDocument()
    expect(row.getByText(/Breakfast included · free cancellation/)).toBeInTheDocument()
    expect(row.getByText('per night')).toBeInTheDocument()
  })

  it('sends the city, the stay and the filters from the url to the backend', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage(
      '/hotels?city=Antalya&checkIn=2026-12-20&checkOut=2026-12-24&adults=3&amenities=WIFI&amenities=SPA&minPrice=50&sort=RATING_DESC',
    )

    await screen.findByRole('article')
    const url = new URL(fetchMock.mock.calls[0][0] as string)

    expect(url.pathname).toMatch(/\/hotels\/search$/)
    expect(url.searchParams.get('city')).toBe('Antalya')
    expect(url.searchParams.get('adults')).toBe('3')
    expect(url.searchParams.getAll('amenities')).toEqual(['WIFI', 'SPA'])
    expect(url.searchParams.get('minPrice')).toBe('50')
    expect(url.searchParams.get('sort')).toBe('RATING_DESC')
  })

  it('sorts from the tabs above the list', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await screen.findByRole('article')
    expect(screen.getByRole('button', { name: 'Cheapest' })).toHaveAttribute('aria-pressed', 'true')

    await user.click(screen.getByRole('button', { name: 'Best rated' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    expect(new URL(fetchMock.mock.calls[1][0] as string).searchParams.get('sort')).toBe(
      'RATING_DESC',
    )
  })

  it('re-runs the search with the filter the user picked and goes back to page one', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage(`${SEARCH_URL}&page=2`)
    await screen.findByRole('article')

    await user.click(screen.getByRole('checkbox', { name: /Swimming pool/ }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    const lastUrl = new URL(fetchMock.mock.calls[1][0] as string)
    expect(lastUrl.searchParams.getAll('amenities')).toContain('POOL')
    expect(lastUrl.searchParams.get('page')).toBe('0')
  })

  it('counts each filter option over the stays on the page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result())))

    renderPage()
    await screen.findByRole('article')

    expect(screen.getByRole('checkbox', { name: /Swimming pool/ }).closest('label')).toHaveTextContent(
      '1',
    )
    expect(screen.getByText(/Counted over the 1 stays on this page/)).toBeInTheDocument()
  })

  it('warns when the answer came from seeded data instead of the provider', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result({ fallbackData: true }))))

    renderPage()

    expect(await screen.findByText(/saved example stays, not live availability/)).toBeInTheDocument()
  })

  it('shows an empty state instead of a blank page when nothing matches', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(result({ content: [], totalElements: 0 }))),
    )

    renderPage()

    expect(await screen.findByText('No stay matches this search')).toBeInTheDocument()
  })

  it('offers a retry when the request fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderPage()

    expect(await screen.findAllByText(/could not be reached/i)).not.toHaveLength(0)
    expect(screen.getAllByRole('button', { name: 'Try again' }).length).toBeGreaterThan(0)
  })

  it('asks for a city before searching anything', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/hotels')

    expect(await screen.findByText('Where to next?')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('collects the stays to compare and opens the comparison (FR-14)', async () => {
    const two = result({
      content: [
        hotel(),
        hotel({
          externalId: 'lp2',
          name: 'Galata Garden Hotel',
          stars: 4,
          providerRating: 8.4,
          offer: { ...hotel().offer, offerId: 'offer-2', nightlyAmount: 96, totalAmount: 192 },
        }),
      ],
      totalElements: 2,
    })
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(two)))
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Galata Garden Hotel')

    const boxes = screen.getAllByRole('checkbox', { name: 'Compare' })
    await user.click(boxes[0])
    expect(screen.getByText('1 stay to compare')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Compare side by side' })).toBeDisabled()

    await user.click(boxes[1])
    expect(screen.getByText('2 stays to compare')).toBeInTheDocument()
    expect(screen.getByText('Bosphorus Palace Hotel · Galata Garden Hotel')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Compare side by side' }))
    expect(await screen.findByText('compare page')).toBeInTheDocument()
  })
})
