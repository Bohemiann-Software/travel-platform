import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../../api/client'
import type { HotelDetail, RoomOffer } from '../../api/hotels'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { HotelDetailPage } from './HotelDetailPage'

/** "Book this room" (WBS-6.2). The rest of the page is covered in HotelDetailPage.test.tsx. */

const PAGE = '/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2'

function room(overrides: Partial<RoomOffer> = {}): RoomOffer {
  return {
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
    ...overrides,
  }
}

function detail(overrides: Partial<HotelDetail> = {}): HotelDetail {
  return {
    hotelId: null,
    source: 'MOCK',
    externalId: 'lp1',
    name: 'Bosphorus Palace Hotel',
    city: 'Istanbul',
    countryCode: 'TR',
    amenities: [],
    ourRating: { average: null, count: 0 },
    nights: 3,
    fallbackData: false,
    rooms: [room()],
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

/** GET returns the hotel; POST is the booking call and answers with `book`. */
function stubApi(
  hotel: HotelDetail = detail(),
  book: () => Promise<Response> = async () => jsonResponse({ id: 7 }, 201),
) {
  const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
    init?.method === 'POST' ? book() : Promise.resolve(jsonResponse(hotel)),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function posts(fetchMock: ReturnType<typeof stubApi>) {
  return fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
}

function postedBody(fetchMock: ReturnType<typeof stubApi>) {
  return JSON.parse(String(posts(fetchMock)[0][1]?.body))
}

function signIn() {
  setToken('traveller-token')
  window.localStorage.setItem(
    'travel-platform.user',
    JSON.stringify({ id: 1, email: 'a@example.com', firstName: 'Ada', lastName: 'Traveller' }),
  )
}

function Elsewhere() {
  const location = useLocation()
  return <p data-testid="location">{`${location.pathname}${location.search}`}</p>
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={[PAGE]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/hotels/:source/:externalId" element={<HotelDetailPage />} />
            <Route path="/login" element={<Elsewhere />} />
            <Route path="/checkout/:bookingId" element={<Elsewhere />} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function bookButton() {
  return screen.findByRole('button', { name: /Book this room/ })
}

describe('HotelDetailPage booking', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('sends a guest to sign in and back to this stay, without booking', async () => {
    const fetchMock = stubApi()
    const user = userEvent.setup()
    renderPage()

    await user.click(await bookButton())

    expect(screen.getByTestId('location')).toHaveTextContent(`/login?next=${encodeURIComponent(PAGE)}`)
    expect(posts(fetchMock)).toHaveLength(0)
  })

  it('books the stay on screen and opens its checkout', async () => {
    signIn()
    const fetchMock = stubApi()
    const user = userEvent.setup()
    renderPage()

    await user.click(await bookButton())

    expect(await screen.findByTestId('location')).toHaveTextContent('/checkout/7')
    expect(posts(fetchMock)).toHaveLength(1)
    expect(new URL(String(posts(fetchMock)[0][0])).pathname).toBe('/api/v1/bookings')
    const body = postedBody(fetchMock)
    expect(body).toMatchObject({
      itemType: 'HOTEL',
      externalOfferId: 'offer-cheap',
      travelerCount: 2,
      serviceStartDate: '2026-12-20',
      serviceEndDate: '2026-12-23',
      totalAmount: 300,
      currency: 'EUR',
      snapshotDetails: {
        hotelName: 'Bosphorus Palace Hotel',
        city: 'Istanbul',
        source: 'MOCK',
        externalId: 'lp1',
        roomName: 'Standard Double Room',
        boardType: 'BREAKFAST',
        rooms: 1,
        nights: 3,
        nightlyAmount: 100,
        refundable: true,
        freeCancellationUntil: '2026-12-18T12:00:00Z',
        fallbackData: false,
      },
    })
    expect(body.hotelId ?? null).toBeNull()
  })

  it('sends the local hotel id when the hotel is stored, and marks example offers', async () => {
    signIn()
    const fetchMock = stubApi(detail({ hotelId: 5, fallbackData: true }))
    const user = userEvent.setup()
    renderPage()

    await user.click(await bookButton())
    await screen.findByTestId('location')

    const body = postedBody(fetchMock)
    expect(body.hotelId).toBe(5)
    expect(body.snapshotDetails.fallbackData).toBe(true)
  })

  it('books the row that was chosen, even when two rows share an offer id', async () => {
    signIn()
    const fetchMock = stubApi(
      detail({
        rooms: [
          room({ offerId: 'shared' }),
          room({ offerId: 'shared', roomName: 'Family Room', nightlyAmount: 150, totalAmount: 450 }),
        ],
      }),
    )
    const user = userEvent.setup()
    renderPage()
    await bookButton()

    await user.click(screen.getAllByRole('radio')[1])
    await user.click(await bookButton())
    await screen.findByTestId('location')

    expect(postedBody(fetchMock)).toMatchObject({
      totalAmount: 450,
      snapshotDetails: { roomName: 'Family Room' },
    })
  })

  it('books once however often the button is clicked', async () => {
    signIn()
    // the answer never arrives, so the page stays in its "booking" state
    const fetchMock = stubApi(detail(), () => new Promise<Response>(() => {}))
    const user = userEvent.setup()
    renderPage()

    const button = await bookButton()
    await user.click(button)
    await user.click(button)

    expect(posts(fetchMock)).toHaveLength(1)
    expect(button).toBeDisabled()
  })

  it('shows why the booking failed and lets the traveller try again', async () => {
    signIn()
    stubApi(detail(), async () => jsonResponse(null, 400, 'serviceStartDate cannot be in the past'))
    const user = userEvent.setup()
    renderPage()

    await user.click(await bookButton())

    expect(await screen.findByText('serviceStartDate cannot be in the past')).toBeInTheDocument()
    expect(screen.queryByTestId('location')).not.toBeInTheDocument()
    await waitFor(async () => expect(await bookButton()).toBeEnabled())
  })
})
