import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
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
    amenities: ['WIFI', 'POOL', 'SPA', 'GYM', 'BREAKFAST'],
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

function renderPage(url = '/hotels?city=Istanbul&checkIn=2026-12-20&checkOut=2026-12-22') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <HotelSearchPage />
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

  it('shows the hotels of a search with both prices and the amenities', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result())))

    renderPage()

    expect(await screen.findByText('Bosphorus Palace Hotel')).toBeInTheDocument()
    expect(screen.getByText(/1 hotels · 2 nights · prices in EUR/)).toBeInTheDocument()

    // scoped to the result card, because the filter panel repeats the amenity names
    const card = within(screen.getByRole('article'))
    expect(card.getByText(/EUR\s*128\.40/)).toBeInTheDocument()
    expect(card.getByText(/EUR\s*256\.80/)).toBeInTheDocument()
    expect(card.getByText('Swimming pool')).toBeInTheDocument()
    expect(card.getByText(/Standard Double Room · Breakfast included/)).toBeInTheDocument()
  })

  it('labels our own rating separately from the external one (UI-03)', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result())))

    renderPage()

    // ours: still unknown, because the reviews module does not exist yet
    expect(await screen.findByText('No ratings yet')).toBeInTheDocument()
    // the provider score is a chip next to the name, labelled as external
    expect(screen.getByText(/External rating 9\.1 \(1204\)/)).toBeInTheDocument()
  })

  it('sends the city, the stay and the filters from the url to the backend', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage(
      '/hotels?city=Antalya&checkIn=2026-12-20&checkOut=2026-12-24&adults=3&amenities=WIFI&amenities=SPA&minPrice=50&sort=RATING_DESC',
    )

    await screen.findByText('Bosphorus Palace Hotel')
    const url = new URL(fetchMock.mock.calls[0][0] as string)

    expect(url.pathname).toMatch(/\/hotels\/search$/)
    expect(url.searchParams.get('city')).toBe('Antalya')
    expect(url.searchParams.get('checkIn')).toBe('2026-12-20')
    expect(url.searchParams.get('adults')).toBe('3')
    expect(url.searchParams.getAll('amenities')).toEqual(['WIFI', 'SPA'])
    expect(url.searchParams.get('minPrice')).toBe('50')
    expect(url.searchParams.get('sort')).toBe('RATING_DESC')
  })

  it('re-runs the search with the filter the user picked', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(result()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Bosphorus Palace Hotel')
    expect(fetchMock).toHaveBeenCalledTimes(1)

    await user.click(screen.getByRole('checkbox', { name: 'Swimming pool' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    const lastUrl = new URL(fetchMock.mock.calls[1][0] as string)
    expect(lastUrl.searchParams.getAll('amenities')).toContain('POOL')
    // changing a filter goes back to the first page
    expect(lastUrl.searchParams.get('page')).toBe('0')
  })

  it('warns when the answer came from seeded data instead of the provider', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(result({ fallbackData: true }))))

    renderPage()

    expect(
      await screen.findByText(/saved example offers, not live availability/),
    ).toBeInTheDocument()
  })

  it('shows an empty state instead of a blank page when nothing matches', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(result({ content: [], totalElements: 0 }))),
    )

    renderPage()

    expect(await screen.findByText('No hotels match this search')).toBeInTheDocument()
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

    expect(await screen.findByText('Where are you going?')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('compares two selected hotels side by side (FR-14)', async () => {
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

    const checkboxes = screen.getAllByRole('checkbox', { name: 'Compare' })
    await user.click(checkboxes[0])
    expect(screen.getByText(/Pick one more hotel to compare/)).toBeInTheDocument()

    await user.click(checkboxes[1])

    const comparison = await screen.findByRole('table')
    expect(within(comparison).getByText('Bosphorus Palace Hotel')).toBeInTheDocument()
    expect(within(comparison).getByText('Galata Garden Hotel')).toBeInTheDocument()
    expect(within(comparison).getByText('Free cancellation')).toBeInTheDocument()
  })
})
