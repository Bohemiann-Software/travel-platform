import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { HotelDetailPage } from './HotelDetailPage'
import type { HotelDetail } from '../../api/hotels'

function detail(overrides: Partial<HotelDetail> = {}): HotelDetail {
  return {
    hotelId: null,
    source: 'MOCK',
    externalId: 'lp1',
    name: 'Bosphorus Palace Hotel',
    city: 'Istanbul',
    countryCode: 'TR',
    address: 'Sahil Yolu 1',
    stars: 5,
    mainPhotoUrl: null,
    thumbnailUrl: null,
    ourRating: { average: null, count: 0 },
    providerRating: 9.1,
    providerReviewCount: 1204,
    amenities: ['WIFI', 'SPA'],
    nights: 3,
    fallbackData: false,
    rooms: [
      {
        offerId: 'offer-cheap',
        roomName: 'Standard Double Room',
        boardType: 'BREAKFAST',
        boardName: 'Breakfast Included',
        maxOccupancy: 2,
        nightlyAmount: 100,
        totalAmount: 300,
        currency: 'EUR',
        refundable: true,
        freeCancellationUntil: '2026-12-18T12:00:00Z',
      },
      {
        offerId: 'offer-family',
        roomName: 'Family Room',
        boardType: 'HALF_BOARD',
        boardName: 'Half Board',
        maxOccupancy: 4,
        nightlyAmount: 150,
        totalAmount: 450,
        currency: 'EUR',
        refundable: false,
        freeCancellationUntil: null,
      },
    ],
    ...overrides,
  }
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(
    JSON.stringify({ success: status < 400, message: status < 400 ? 'Success' : 'Not found', data: body }),
    { status, headers: { 'Content-Type': 'application/json' } },
  )
}

function renderPage(url = '/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/hotels/:source/:externalId" element={<HotelDetailPage />} />
            <Route path="/hotels" element={<p>search page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('HotelDetailPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows the room options with board type, occupancy and both prices (FR-15)', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    expect(await screen.findByRole('heading', { name: /Bosphorus Palace Hotel/ })).toBeInTheDocument()

    const rooms = within(screen.getByRole('list', { name: 'Room options' }))
    expect(rooms.getByText('Standard Double Room')).toBeInTheDocument()
    expect(rooms.getByText('Family Room')).toBeInTheDocument()
    expect(rooms.getByText('Breakfast included')).toBeInTheDocument()
    expect(rooms.getByText('up to 4 guests')).toBeInTheDocument()
    // the cheapest room is first: total for three nights and its nightly price
    expect(rooms.getByText(/EUR\s*300\.00/)).toBeInTheDocument()
    expect(rooms.getByText(/EUR\s*100\.00/)).toBeInTheDocument()
    expect(rooms.getByText(/EUR\s*450\.00/)).toBeInTheDocument()
  })

  it('marks a refundable room with its deadline and a non-refundable one as such', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    expect(await screen.findByText(/Free cancellation until/)).toBeInTheDocument()
    expect(screen.getByText('Non-refundable')).toBeInTheDocument()
  })

  it('asks the backend for the stay that is in the url', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(detail()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/hotels/LITEAPI/lp2b66a?checkIn=2026-12-20&checkOut=2026-12-23&adults=3&currency=USD')
    await screen.findByText('Standard Double Room')

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toContain('/hotels/offers/LITEAPI/lp2b66a')
    expect(url.searchParams.get('checkIn')).toBe('2026-12-20')
    expect(url.searchParams.get('checkOut')).toBe('2026-12-23')
    expect(url.searchParams.get('adults')).toBe('3')
    expect(url.searchParams.get('currency')).toBe('USD')
  })

  it('keeps our rating and the provider score apart', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    expect(await screen.findByText('No ratings yet')).toBeInTheDocument()
    expect(screen.getByText(/Provider score 9\.1 from 1204 reviews/)).toBeInTheDocument()
  })

  it('holds the review and recommendation slots of the other modules', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Standard Double Room')

    await user.click(screen.getByRole('tab', { name: 'Reviews' }))
    expect(screen.getByText('WBS-12.2')).toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Recommended' }))
    expect(screen.getByText('WBS-9.1')).toBeInTheDocument()
  })

  it('shows only the amenity codes the provider could be mapped to', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail({ amenities: [] }))))
    const user = userEvent.setup()

    renderPage()
    await screen.findByText('Standard Double Room')

    await user.click(screen.getByRole('tab', { name: 'Amenities' }))
    expect(
      screen.getByText('The provider did not report amenities for this hotel'),
    ).toBeInTheDocument()
  })

  it('warns when the offers came from seeded data', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail({ fallbackData: true }))))

    renderPage()

    expect(await screen.findByText(/saved example offers/)).toBeInTheDocument()
  })

  it('shows the backend message and a way back when the hotel has no availability', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(
          JSON.stringify({
            success: false,
            message: 'No room option is available for hotel lp1 on these dates',
            data: null,
          }),
          { status: 404, headers: { 'Content-Type': 'application/json' } },
        ),
      ),
    )

    renderPage()

    expect(
      await screen.findByText('No room option is available for hotel lp1 on these dates'),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to hotel search' })).toBeInTheDocument()
  })
})
