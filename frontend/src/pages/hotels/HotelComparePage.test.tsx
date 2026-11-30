import { render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { HotelComparePage } from './HotelComparePage'
import type { HotelDetail } from '../../api/hotels'

function detail(name: string, nightly: number, overrides: Partial<HotelDetail> = {}): HotelDetail {
  return {
    hotelId: null,
    source: 'MOCK',
    externalId: name.toLowerCase().replace(/\s/g, '-'),
    name,
    city: 'Istanbul',
    countryCode: 'TR',
    address: 'Sahil Yolu 1',
    stars: 4,
    mainPhotoUrl: null,
    thumbnailUrl: null,
    ourRating: { average: null, count: 0 },
    providerRating: 8.4,
    providerReviewCount: 210,
    amenities: ['WIFI'],
    nights: 2,
    fallbackData: false,
    rooms: [
      {
        offerId: `${name}-offer`,
        roomName: 'Double room',
        boardType: 'BREAKFAST',
        boardName: 'Breakfast',
        maxOccupancy: 2,
        nightlyAmount: nightly,
        totalAmount: nightly * 2,
        currency: 'EUR',
        refundable: true,
        freeCancellationUntil: '2026-12-18T12:00:00Z',
      },
    ],
    ...overrides,
  }
}

function jsonResponse(body: unknown): Response {
  return new Response(JSON.stringify({ success: true, message: 'Success', data: body }), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  })
}

const URL_TWO =
  '/hotels/compare?ids=MOCK:lp1,MOCK:lp2&checkIn=2026-12-20&checkOut=2026-12-22&adults=2&rooms=1&currency=EUR&city=Istanbul'

function renderPage(url = URL_TWO) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/hotels/compare" element={<HotelComparePage />} />
            <Route path="/hotels" element={<p>search page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('HotelComparePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('asks for at least two stays', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/hotels/compare?ids=MOCK:lp1')

    expect(await screen.findByText('Pick at least two stays to compare')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('fetches every chosen stay for the same dates', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(detail('Bosphorus Palace', 120)))
      .mockResolvedValueOnce(jsonResponse(detail('Galata Garden', 95)))
    vi.stubGlobal('fetch', fetchMock)

    renderPage()
    await screen.findByRole('table')

    expect(fetchMock).toHaveBeenCalledTimes(2)
    const first = new URL(fetchMock.mock.calls[0][0] as string)
    const second = new URL(fetchMock.mock.calls[1][0] as string)
    expect(first.pathname).toContain('/hotels/offers/MOCK/lp1')
    expect(second.pathname).toContain('/hotels/offers/MOCK/lp2')
    expect(first.searchParams.get('checkIn')).toBe('2026-12-20')
    expect(second.searchParams.get('currency')).toBe('EUR')
  })

  it('puts the stays side by side and marks the better value in each row', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse(detail('Bosphorus Palace', 120)))
        .mockResolvedValueOnce(jsonResponse(detail('Galata Garden', 95))),
    )

    renderPage()

    const table = within(await screen.findByRole('table'))
    expect(table.getByRole('columnheader', { name: 'Bosphorus Palace' })).toBeInTheDocument()
    expect(table.getByRole('columnheader', { name: 'Galata Garden' })).toBeInTheDocument()
    expect(table.getByRole('rowheader', { name: 'Price per night' })).toBeInTheDocument()
    expect(table.getByRole('rowheader', { name: 'Total for 2 nights' })).toBeInTheDocument()
    expect(table.getByRole('rowheader', { name: 'Free cancellation' })).toBeInTheDocument()

    // the cheaper stay is highlighted, the dearer one is not
    const cheaper = table.getByText(/EUR\s*95\.00/).closest('td')
    const dearer = table.getByText(/EUR\s*120\.00/).closest('td')
    expect(cheaper).toHaveClass('is-better')
    expect(dearer).not.toHaveClass('is-better')
  })

  it('offers a booking button per stay and a way back to the results', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse(detail('Bosphorus Palace', 120)))
        .mockResolvedValueOnce(jsonResponse(detail('Galata Garden', 95))),
    )

    renderPage()
    await screen.findByRole('table')

    expect(screen.getByRole('button', { name: /Book Bosphorus Palace/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Book Galata Garden/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to hotel results' })).toBeInTheDocument()
  })

  it('reports a failed request with a retry', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderPage()

    expect(await screen.findByText(/could not be reached/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
