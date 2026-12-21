import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import { ToastProvider } from '../../components'
import { readPayChain, rememberPayChain } from '../trips/trip-booking'
import { PaymentResultPage } from './PaymentResultPage'

function booking(overrides: Partial<Booking> = {}): Booking {
  return {
    id: 7,
    bookingNumber: 'PRN-2HT6',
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
    snapshotDetails: { hotelName: 'Casa do Mercado' },
    expiresAt: '2099-01-01T00:00:00Z',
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

/** Each read of the booking list returns the next one; the last one repeats. */
function stubBookings(...lists: Booking[][]) {
  let reads = 0
  const fetchMock = vi.fn(() =>
    Promise.resolve(jsonResponse(lists[Math.min(reads++, lists.length - 1)])),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderPage(query: string) {
  return render(
    <MemoryRouter initialEntries={[`/payment-result${query}`]}>
      <ToastProvider>
        <PaymentResultPage />
      </ToastProvider>
    </MemoryRouter>,
  )
}

const RETURNED = (status: string) => `?bookingNumber=PRN-2HT6&status=${status}`
const heading = (name: string) => screen.findByRole('heading', { name })

describe('PaymentResultPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    window.sessionStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  const otherPart = () => booking({ id: 9, bookingNumber: 'PRN-9ZZZ', status: 'PENDING_PAYMENT' })

  it('offers the next part of the trip the paid booking belongs to', async () => {
    rememberPayChain(0, [7, 9])
    stubBookings([booking(), otherPart()])
    renderPage(RETURNED('success'))
    await heading('Booking confirmed')

    expect(screen.getByRole('button', { name: 'Pay the next one' })).toBeInTheDocument()
  })

  it('does not offer the part left from another trip', async () => {
    rememberPayChain(0, [8, 9])
    stubBookings([booking(), otherPart()])
    renderPage(RETURNED('success'))
    await heading('Booking confirmed')

    expect(screen.queryByRole('button', { name: 'Pay the next one' })).not.toBeInTheDocument()
    expect(screen.queryByText(/one more part to pay/)).not.toBeInTheDocument()
    expect(readPayChain()).toEqual({ tripId: 0, bookingIds: [8, 9] })
  })

  it('confirms a paid booking and links to it', async () => {
    stubBookings([booking()])
    renderPage(RETURNED('success'))

    expect(await heading('Booking confirmed')).toBeInTheDocument()
    expect(screen.getByText(/Keep reference PRN-2HT6/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'View booking' })).toHaveAttribute('href', '/bookings/7')
  })

  it('shows the receipt of the paid stay', async () => {
    stubBookings([
      booking({
        snapshotDetails: {
          hotelName: 'Casa do Mercado',
          city: 'Porto',
          roomName: 'Double Room',
          rooms: 1,
          nights: 3,
          nightlyAmount: 100,
        },
      }),
    ])
    renderPage(RETURNED('success'))
    await heading('Booking confirmed')

    expect(screen.queryByText('Confirmed')).not.toBeInTheDocument()
    expect(screen.getByText('Casa do Mercado, Porto')).toBeInTheDocument()
    expect(screen.getByText('Double Room · 2 travellers')).toBeInTheDocument()
    expect(screen.getByText(/16 Mar 2099.*19 Mar 2099/)).toBeInTheDocument()
    expect(screen.getByText('Total paid').closest('.receipt')).toHaveTextContent(
      /3 nights × EUR\s*100\.00/,
    )
    expect(screen.getByText('Total paid')).toBeInTheDocument()
  })

  it('says until when the price is still held after a failed payment', async () => {
    stubBookings([booking({ status: 'PENDING_PAYMENT' })])
    renderPage(RETURNED('failed'))
    await heading('Payment did not go through')

    expect(screen.getByText(/price is held until/i)).toBeInTheDocument()
    expect(screen.getByText('To pay')).toBeInTheDocument()
    expect(screen.queryByText('Total paid')).not.toBeInTheDocument()
  })

  it('believes the booking, not a success written in the address', async () => {
    stubBookings([booking({ status: 'PENDING_PAYMENT' })])
    renderPage(RETURNED('success'))

    expect(await heading('Your payment is being checked')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Booking confirmed' })).not.toBeInTheDocument()
  })

  it('offers to check a pending payment again', async () => {
    const user = userEvent.setup()
    stubBookings([booking({ status: 'PENDING_PAYMENT' })], [booking()])
    renderPage(RETURNED('pending'))
    await heading('Your payment is being checked')

    await user.click(screen.getByRole('button', { name: 'Check again' }))

    expect(await heading('Booking confirmed')).toBeInTheDocument()
  })

  it('offers another try after a failed payment', async () => {
    stubBookings([booking({ status: 'PENDING_PAYMENT' })])
    renderPage(RETURNED('failed'))

    expect(await heading('Payment did not go through')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Try again' })).toHaveAttribute('href', '/checkout/7')
  })

  it.each(['CANCELLED', 'EXPIRED'] as const)(
    'tells the traveller to contact support when the booking is %s',
    async (status) => {
      stubBookings([booking({ status })])
      renderPage(RETURNED('failed'))

      expect(await heading('This booking is no longer open')).toBeInTheDocument()
      expect(screen.getByText(/contact support/i)).toHaveTextContent('PRN-2HT6')
      expect(screen.queryByRole('link', { name: 'Try again' })).not.toBeInTheDocument()
    },
  )

  it('leads to My bookings when the address names no booking', async () => {
    stubBookings([booking()])
    renderPage('?status=failed')

    expect(await heading('Payment did not go through')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to My bookings' })).toHaveAttribute('href', '/bookings')
  })

  it('shows an error that can be retried when the bookings cannot be read', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.resolve(jsonResponse(null, 500, 'Something went wrong'))),
    )
    renderPage(RETURNED('success'))

    expect(await screen.findByText('Something went wrong')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Booking confirmed' })).not.toBeInTheDocument()
  })
})
