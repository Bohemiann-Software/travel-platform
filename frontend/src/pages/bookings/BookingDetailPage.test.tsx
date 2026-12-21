import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import { ToastProvider } from '../../components'
import { BookingDetailPage } from './BookingDetailPage'

function booking(overrides: Partial<Booking> = {}): Booking {
  return {
    id: 7,
    bookingNumber: 'PRN-2HT6AB',
    itemType: 'HOTEL',
    hotelId: null,
    packageId: null,
    externalOfferId: 'offer-1',
    status: 'CONFIRMED',
    travelerCount: 2,
    serviceStartDate: '2099-03-16',
    serviceEndDate: '2099-03-19',
    totalAmount: 300,
    currency: 'EUR',
    snapshotDetails: {
      hotelName: 'Casa do Mercado',
      city: 'Lisbon',
      roomName: 'Double Room',
      nights: 3,
    },
    expiresAt: '2099-01-01T00:00:00Z',
    cancelledAt: null,
    createdAt: '2026-12-10T12:00:00',
    ...overrides,
  }
}

const PAYABLE = booking({ status: 'PENDING_PAYMENT' })

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

/** GET returns the next answer in turn (the last one repeats); POST cancels. */
function stubApi(...answers: (() => Response)[]) {
  let reads = 0
  const fetchMock = vi.fn((_url: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      return Promise.resolve(jsonResponse({ ...PAYABLE, status: 'CANCELLED' }))
    }
    return Promise.resolve(answers[Math.min(reads++, answers.length - 1)]())
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/bookings/7']}>
      <ToastProvider>
        <Routes>
          <Route path="/bookings/:bookingId" element={<BookingDetailPage />} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

const checkoutLink = () => screen.queryByRole('link', { name: 'Continue to checkout' })
const cancelButton = () => screen.queryByRole('button', { name: 'Cancel booking' })

describe('BookingDetailPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows what was booked', async () => {
    const fetchMock = stubApi(() => jsonResponse(booking()))
    renderPage()

    expect(await screen.findByRole('heading', { name: 'PRN-2HT6AB' })).toBeInTheDocument()
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/bookings/7')
    expect(screen.getByText('Confirmed')).toBeInTheDocument()
    expect(screen.getByText('Casa do Mercado, Lisbon')).toBeInTheDocument()
    expect(screen.getByText('16 Mar 2099 – 19 Mar 2099')).toBeInTheDocument()
    expect(screen.getByText('3 nights · Double Room')).toBeInTheDocument()
    expect(screen.getByText('2')).toBeInTheDocument()
    expect(screen.getByText(/EUR\s*300\.00/)).toBeInTheDocument()
    expect(screen.getByText('10 Dec 2026')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My bookings' })).toHaveAttribute('href', '/bookings')
    expect(checkoutLink()).not.toBeInTheDocument()
    expect(cancelButton()).not.toBeInTheDocument()
  })

  it('shows a booking that was saved without a snapshot', async () => {
    stubApi(() => jsonResponse(booking({ snapshotDetails: null })))
    renderPage()

    expect(await screen.findByText('Hotel booking')).toBeInTheDocument()
  })

  it('lets a booking waiting for payment be paid or cancelled', async () => {
    stubApi(
      () => jsonResponse(PAYABLE),
      () =>
        jsonResponse(booking({ status: 'CANCELLED', cancelledAt: '2026-12-11T09:00:00' })),
    )
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Pending payment')
    expect(checkoutLink()).toHaveAttribute('href', '/checkout/7')

    await user.click(screen.getByRole('button', { name: 'Cancel booking' }))
    const dialog = screen.getByRole('dialog')
    await user.click(
      Array.from(dialog.querySelectorAll('button')).find(
        (button) => button.textContent === 'Cancel booking',
      )!,
    )

    expect(await screen.findByText('Cancelled')).toBeInTheDocument()
    expect(screen.getByText('11 Dec 2026')).toBeInTheDocument()
    expect(checkoutLink()).not.toBeInTheDocument()
    expect(cancelButton()).not.toBeInTheDocument()
  })

  it('offers no action once the price hold has expired', async () => {
    stubApi(() => jsonResponse({ ...PAYABLE, expiresAt: '2020-01-01T00:00:00Z' }))
    renderPage()

    await screen.findByText('Pending payment')
    expect(checkoutLink()).not.toBeInTheDocument()
    expect(cancelButton()).not.toBeInTheDocument()
  })

  it('says so when the booking does not exist', async () => {
    stubApi(() => jsonResponse(null, 404, 'Booking not found with id: 7'))
    renderPage()

    expect(await screen.findByText('Booking not found with id: 7')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My bookings' })).toHaveAttribute('href', '/bookings')
  })

  it('offers a review and the hotel page in the booking card once the stay is over', async () => {
    stubApi(() =>
      jsonResponse(
        booking({
          status: 'COMPLETED',
          hotelId: 3,
          serviceStartDate: '2026-12-03',
          serviceEndDate: '2026-12-05',
          snapshotDetails: { hotelName: 'Casa do Mercado', city: 'Lisbon', source: 'MOCK', externalId: 'h-1' },
        }),
      ),
    )
    renderPage()

    expect(await screen.findByRole('link', { name: 'Write a review' })).toHaveAttribute('href', '/hotels/MOCK/h-1#reviews')
    expect(screen.getByRole('link', { name: 'Open the hotel page' })).toHaveAttribute(
      'href',
      expect.stringContaining('/hotels/MOCK/h-1?checkIn=2026-12-03'),
    )
  })

  it('does not offer a review before the stay has happened', async () => {
    stubApi(() =>
      jsonResponse(
        booking({ hotelId: 3, snapshotDetails: { hotelName: 'Casa do Mercado', source: 'MOCK', externalId: 'h-1' } }),
      ),
    )
    renderPage()

    expect(await screen.findByRole('link', { name: 'Open the hotel page' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Write a review' })).toBeNull()
  })
})
