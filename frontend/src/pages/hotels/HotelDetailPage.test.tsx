import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { HotelDetailPage } from './HotelDetailPage'
import { readPlan } from '../plan/plan-store'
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

function jsonResponse(body: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data: body }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPage(url = '/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/hotels/:source/:externalId" element={<HotelDetailPage />} />
            <Route path="/hotels" element={<p>search page</p>} />
            <Route path="/summary" element={<p>trip summary</p>} />
            <Route path="/plan" element={<p>planner page</p>} />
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

  it('names the stay and keeps our reviews apart from the external score', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Bosphorus Palace Hotel' })).toBeInTheDocument()
    expect(screen.getByText('Sahil Yolu 1')).toBeInTheDocument()
    expect(screen.getByText('No reviews from completed bookings yet')).toBeInTheDocument()
    expect(screen.getByText('External score 9.1')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Hotels in Istanbul' })).toBeInTheDocument()
  })

  it('puts only the stay on the map, under About this stay, and the airport only when the trip comes from a flight', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(
          detail({
            city: 'Istanbul',
            latitude: 41.0,
            longitude: 28.97,
            description: 'A quiet hotel overlooking the water.',
          }),
        ),
      ),
    )

    renderPage()

    const map = await screen.findByRole('img', { name: /^Map showing Bosphorus Palace Hotel$/ })
    expect(map).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /my location/i })).not.toBeInTheDocument()

    const about = screen.getByRole('region', { name: 'About this stay' })
    const where = screen.getByRole('region', { name: 'Where it is' })
    expect(about.compareDocumentPosition(where) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('shows selectable room options, cheapest first', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    const group = within(await screen.findByRole('radiogroup', { name: /Room options at Bosphorus Palace Hotel/ }))
    const radios = group.getAllByRole('radio')
    expect(radios).toHaveLength(2)
    expect(radios[0]).toBeChecked()
    expect(group.getByText('Standard Double Room')).toBeInTheDocument()
    expect(group.getByText(/Free cancellation until/)).toBeInTheDocument()
    expect(group.getByText('Sleeps 2')).toBeInTheDocument()
    expect(group.getByText('Family Room')).toBeInTheDocument()
    expect(group.getByText('Non-refundable')).toBeInTheDocument()
    expect(group.getByText('Sleeps 4')).toBeInTheDocument()
  })

  it('adds the stay up in the booking rail and stays in sync between cards and rail select', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))
    const user = userEvent.setup()

    renderPage()
    await screen.findByRole('radiogroup')

    // the cheapest room is chosen to begin with
    const rail = screen.getByRole('complementary')
    expect(within(rail).getByText('Standard Double Room')).toBeInTheDocument()
    expect(within(rail).getByText(/^EUR\s*300\.00$/)).toBeInTheDocument()

    // selecting a room card updates the booking rail and select dropdown
    await user.click(screen.getAllByRole('radio')[1])

    expect(within(rail).getByText('Family Room')).toBeInTheDocument()
    expect(within(rail).getByText(/^EUR\s*450\.00$/)).toBeInTheDocument()
    expect(within(rail).getByText(/non-refundable/i)).toBeInTheDocument()

    // selecting from the booking rail dropdown updates the room cards too
    const railSelect = within(rail).getByLabelText('Room option')
    expect(railSelect).toHaveValue('1')
    await user.selectOptions(railSelect, '0')
    expect(screen.getAllByRole('radio')[0]).toBeChecked()
    expect(within(rail).getByText('Standard Double Room')).toBeInTheDocument()
  })

  it('lets the traveller choose other dates, also when there are no rooms on the first ones', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(null, 404, 'No rooms on these dates'))
      .mockImplementation(() => Promise.resolve(jsonResponse(detail())))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage('/hotels/MOCK/lp1?checkIn=2099-03-10&checkOut=2099-03-12&adults=2&rooms=1&currency=EUR&plan=own')
    expect(await screen.findByText('No rooms on these dates')).toBeInTheDocument()

    const setDate = async (label: RegExp, value: string) => {
      await user.clear(screen.getByLabelText(label))
      await user.type(screen.getByLabelText(label), value)
    }
    await setDate(/Check-out/, '2099-03-09')
    await user.click(screen.getByRole('button', { name: 'Show rooms' }))
    expect(fetchMock).toHaveBeenCalledTimes(1)
    await setDate(/Check-in/, '2099-04-01')
    await setDate(/Check-out/, '2099-04-05')
    await user.click(screen.getByRole('button', { name: 'Increase Adults' }))
    await user.click(screen.getByRole('button', { name: 'Show rooms' }))

    expect(await screen.findByRole('radiogroup')).toBeInTheDocument()
    const asked = new URL(fetchMock.mock.calls[1][0] as string).searchParams
    expect(asked.get('checkIn')).toBe('2099-04-01')
    expect(asked.get('checkOut')).toBe('2099-04-05')
    expect(asked.get('adults')).toBe('3')
    expect(asked.get('currency')).toBe('EUR')
  })

  it('shows the hotel with the next dates when the stay of a finished booking is opened', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(null, 404, 'No room option is available for hotel lp1 on these dates'))
      .mockImplementation(() => Promise.resolve(jsonResponse(detail())))
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/hotels/MOCK/lp1?checkIn=2020-09-20&checkOut=2020-09-23&adults=2&rooms=1&currency=EUR')

    expect(await screen.findByRole('radiogroup')).toBeInTheDocument()
    expect(screen.getByText(/is over, so there are no rooms for it/)).toBeInTheDocument()
    expect(screen.queryByText(/No room option is available/)).toBeNull()
    expect(fetchMock).toHaveBeenCalledTimes(2)
    const next = new URL(fetchMock.mock.calls[1][0] as string).searchParams
    expect(next.get('checkIn')! > '2026-12-01').toBe(true)
  })

  it('asks the backend for the stay that is in the url', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(detail()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/hotels/LITEAPI/lp2b66a?checkIn=2026-12-20&checkOut=2026-12-23&adults=3&currency=USD')
    await screen.findByRole('radiogroup')

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toContain('/hotels/offers/LITEAPI/lp2b66a')
    expect(url.searchParams.get('checkIn')).toBe('2026-12-20')
    expect(url.searchParams.get('adults')).toBe('3')
    expect(url.searchParams.get('currency')).toBe('USD')
  })

  it('lists the mapped amenities, and says so when there are none', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))
    const { unmount } = renderPage()

    expect(await screen.findByText('Wi-Fi')).toBeInTheDocument()
    expect(screen.getByText('Spa')).toBeInTheDocument()
    unmount()

    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail({ amenities: [] }))))
    renderPage()
    expect(await screen.findByText(/did not report facilities we can map/)).toBeInTheDocument()
  })

  it('shows reviews and invites guests to log in for recommendations', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Reviews' })).toBeInTheDocument()
    // a hotel that is not stored locally cannot have reviews, so none are requested
    expect(screen.getByText(/has no booking with us yet/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Log in for recommendations' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Similar stays you may like' })).toBeInTheDocument()
  })

  it('warns when the offers came from seeded data', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail({ fallbackData: true }))))

    renderPage()

    expect(await screen.findByText(/We could not load stays right now/)).toBeInTheDocument()
  })

  it('shows the backend message and a way back when the stay has no availability', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValue(
          jsonResponse(null, 404, 'No room option is available for hotel lp1 on these dates'),
        ),
    )

    renderPage()

    expect(
      await screen.findByText('No room option is available for hotel lp1 on these dates'),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to hotel results' })).toBeInTheDocument()
  })
})

describe('HotelDetailPage descriptive content', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows the provider gallery, the description and what is nearby', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(
          detail({
            description: 'A small hotel beside the tram stop.\n\nBreakfast is included.',
            images: [
              { url: 'https://img.example/1.jpg', caption: 'building' },
              { url: 'https://img.example/2.jpg', caption: 'lobby' },
              { url: 'https://img.example/3.jpg', caption: null },
              { url: 'https://img.example/4.jpg', caption: null },
            ],
            landmarks: [
              { name: 'Süleymaniye Mosque', category: 'religious', distanceKm: 0.9 },
              { name: 'Hagia Sophia', category: 'landmark', distanceKm: 3.2 },
            ],
          }),
        ),
      ),
    )

    renderPage()

    // the caption becomes the alt text, so the gallery still means something unseen
    expect(await screen.findByAltText(/building/)).toBeInTheDocument()
    expect(screen.getByAltText(/lobby/)).toBeInTheDocument()
    // three tiles are shown and the rest are reachable through the clickable lightbox
    const allPhotosButton = screen.getByRole('button', { name: /View all 4 photos/ })
    expect(allPhotosButton).toBeInTheDocument()

    const user = userEvent.setup()
    await user.click(allPhotosButton)

    const dialog = screen.getByRole('dialog', { name: /Bosphorus Palace Hotel photo gallery/ })
    expect(within(dialog).getByText('3 / 4')).toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Next photo' }))
    expect(within(dialog).getByText('4 / 4')).toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Photo 1' }))
    expect(within(dialog).getByText('1 / 4')).toBeInTheDocument()
    expect(within(dialog).getByText('building')).toBeInTheDocument()

    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    expect(screen.getByText('A small hotel beside the tram stop.')).toBeInTheDocument()
    expect(screen.getByText('Breakfast is included.')).toBeInTheDocument()

    // the nearest one is named under the title, in metres below a kilometre
    expect(screen.getByText('900 m from Süleymaniye Mosque')).toBeInTheDocument()
    const nearby = screen.getByRole('region', { name: 'What is nearby' })
    expect(within(nearby).getByText(/Hagia Sophia · 3.2 km/)).toBeInTheDocument()
  })

  it('falls back to the search photos and hides the empty sections', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(
          detail({
            mainPhotoUrl: 'https://img.example/main.jpg',
            thumbnailUrl: 'https://img.example/thumb.jpg',
            description: null,
            images: [],
            landmarks: [],
          }),
        ),
      ),
    )

    renderPage()

    expect(await screen.findByAltText(/Bosphorus Palace Hotel, photo 1/)).toBeInTheDocument()
    expect(screen.queryByText(/View all \d+ photos/)).not.toBeInTheDocument()
    // a section with nothing in it is not shown at all, rather than shown empty
    expect(screen.queryByRole('region', { name: 'About this stay' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'What is nearby' })).not.toBeInTheDocument()
  })

  it('says so when the provider has no photograph at all', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(detail({ images: [], landmarks: [] }))),
    )

    renderPage()

    expect(await screen.findByText('No photo from the provider')).toBeInTheDocument()
  })
})

describe('HotelDetailPage while a trip is being planned', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    window.sessionStorage.clear()
  })

  it('puts the chosen room in the trip instead of booking it on its own', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(detail()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    renderPage('/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2&rooms=1&plan=both')

    await user.click(await screen.findByRole('radio', { name: /Family Room/ }))
    await user.click(screen.getByRole('button', { name: 'Choose this room' }))

    expect(await screen.findByText('trip summary')).toBeInTheDocument()
    const kept = readPlan().hotel!
    expect(kept.hotel.offer.offerId).toBe('offer-family')
    expect(kept.hotel.externalId).toBe('lp1')
    expect(kept.stay).toEqual({ checkIn: '2026-12-20', checkOut: '2026-12-23', adults: 2, rooms: 1 })
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)
  })

  it('goes back to the planner when the package is the traveller\'s own', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(detail())))
    const user = userEvent.setup()
    renderPage('/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2&plan=own')

    await user.click(await screen.findByRole('button', { name: 'Choose this room' }))

    expect(await screen.findByText('planner page')).toBeInTheDocument()
  })
})
