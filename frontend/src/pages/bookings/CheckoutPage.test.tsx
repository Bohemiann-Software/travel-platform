import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { CheckoutPage } from './CheckoutPage'

function booking(overrides: Partial<Booking> = {}): Booking {
  return {
    id: 7,
    bookingNumber: 'PRN-2HT6',
    itemType: 'HOTEL',
    hotelId: null,
    packageId: null,
    externalOfferId: 'offer-1',
    status: 'PENDING_PAYMENT',
    travelerCount: 2,
    serviceStartDate: '2026-12-20',
    serviceEndDate: '2026-12-23',
    totalAmount: 300,
    currency: 'EUR',
    snapshotDetails: {
      hotelName: 'Casa do Mercado',
      city: 'Porto',
      source: 'MOCK',
      externalId: 'lp1',
      roomName: 'Double Room',
      rooms: 1,
      nights: 3,
    },
    expiresAt: new Date(Date.now() + 30 * 60_000).toISOString(),
    cancelledAt: null,
    createdAt: '2026-12-10T12:00:00',
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function stubBooking(value: Booking) {
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const pathname = new URL(String(input)).pathname
    if (pathname === '/api/v1/auth/me') {
      return Promise.resolve(
        jsonResponse({
          id: 1,
          email: 'ada@example.com',
          firstName: 'Ada',
          lastName: 'Traveller',
          roles: ['ROLE_USER'],
        }),
      )
    }
    return Promise.resolve(jsonResponse(value))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function Elsewhere() {
  return <p data-testid="location">{useLocation().pathname}</p>
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/checkout/7']}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/checkout/:bookingId" element={<CheckoutPage />} />
            <Route path="/bookings/:bookingId" element={<Elsewhere />} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

const payButton = () => screen.queryByRole('button', { name: 'Continue to secure payment' })

describe('CheckoutPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('reads the booking in the address and names the stay', async () => {
    const fetchMock = stubBooking(booking())
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Book Casa do Mercado' })).toBeInTheDocument()
    expect(
      fetchMock.mock.calls.some(([url]) => new URL(String(url)).pathname === '/api/v1/bookings/7'),
    ).toBe(true)
  })

  it('shows the four steps, with reviewing as the current one', async () => {
    stubBooking(booking())
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    for (const step of ['Choose room', 'Review details', 'Pay securely', 'Confirmed']) {
      expect(screen.getByText(step)).toBeInTheDocument()
    }
    expect(screen.getByText('Review details').closest('li')).toHaveAttribute('aria-current', 'step')
  })

  it('shows who is staying, the stay and the total', async () => {
    stubBooking(booking())
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    expect(await screen.findByText('Ada Traveller')).toBeInTheDocument()
    expect(screen.getByText('ada@example.com')).toBeInTheDocument()
    expect(screen.getByText(/20 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/23 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/3 nights · Double Room/)).toBeInTheDocument()
    expect(screen.getByText(/EUR\s*300\.00/)).toBeInTheDocument()
  })

  it('says until when the price is held, with payment still closed', async () => {
    const held = booking()
    stubBooking(held)
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' }).format(
      new Date(held.expiresAt),
    )
    expect(screen.getByText(new RegExp(`Price held until ${time}`))).toBeInTheDocument()
    expect(payButton()).toBeDisabled()
    expect(screen.getByText('Payment is not available yet')).toBeInTheDocument()
  })

  it('links back to the same hotel and dates', async () => {
    stubBooking(booking())
    renderPage()

    expect(await screen.findByRole('link', { name: 'Change room or dates' })).toHaveAttribute(
      'href',
      '/hotels/MOCK/lp1?checkIn=2026-12-20&checkOut=2026-12-23&adults=2&rooms=1&currency=EUR',
    )
  })

  it('still works for a booking saved without a snapshot', async () => {
    stubBooking(booking({ snapshotDetails: null }))
    renderPage()

    expect(
      await screen.findByRole('heading', { name: 'Complete your booking' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change room or dates' })).toHaveAttribute(
      'href',
      '/hotels',
    )
  })

  it.each(['CONFIRMED', 'CANCELLED', 'EXPIRED', 'COMPLETED'] as const)(
    'sends a %s booking to its detail page',
    async (status) => {
      stubBooking(booking({ status }))
      renderPage()

      expect(await screen.findByTestId('location')).toHaveTextContent('/bookings/7')
    },
  )

  it('offers a new search instead of payment once the hold has run out', async () => {
    stubBooking(booking({ expiresAt: new Date(Date.now() - 1000).toISOString() }))
    renderPage()

    expect(await screen.findByText('This price hold has expired')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Search stays again' })).toHaveAttribute('href', '/hotels')
    expect(payButton()).not.toBeInTheDocument()
  })

  it('explains an unknown booking and leads to My bookings', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(null, 404, 'Booking not found with id: 7')),
    )
    renderPage()

    expect(await screen.findByText('Booking not found with id: 7')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My bookings' })).toHaveAttribute('href', '/bookings')
  })
})
