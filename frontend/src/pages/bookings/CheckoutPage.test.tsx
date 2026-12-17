import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import type { UserResponse } from '../../api/types'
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

function stubBooking(value: Booking, userOverrides: Partial<UserResponse> = {}) {
  let currentUser: UserResponse = {
    id: 1,
    email: 'ada@example.com',
    firstName: 'Ada',
    lastName: 'Traveller',
    roles: ['ROLE_USER'],
    ...userOverrides,
  }
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
    const pathname = new URL(String(input)).pathname
    if (pathname === '/api/v1/auth/me') {
      return Promise.resolve(jsonResponse(currentUser))
    }
    if (pathname === '/api/v1/users/me' && init?.method === 'PUT') {
      const body = JSON.parse(String(init.body ?? '{}'))
      currentUser = {
        ...currentUser,
        ...body,
        paymentProfileComplete: Boolean(
          body.phoneNumber && body.identityNumber && body.address && body.city && body.country,
        ),
      }
      return Promise.resolve(jsonResponse(currentUser, 200, 'Profile updated successfully'))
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

  it('uses package details and links back to the booked package', async () => {
    stubBooking(
      booking({
        itemType: 'PACKAGE',
        packageId: 12,
        externalOfferId: null,
        snapshotDetails: { packageTitle: 'Rome in four days', city: 'Rome' },
      }),
    )
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Book Rome in four days' })).toBeInTheDocument()
    expect(screen.getByText('Choose package')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Who is travelling' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change package or departure' })).toHaveAttribute(
      'href',
      '/packages/12',
    )
    expect(screen.getByRole('complementary', { name: 'Your package' })).toHaveTextContent(
      'Rome in four days, Rome',
    )
  })

  it('shows the four steps, with reviewing as the current one', async () => {
    stubBooking(booking())
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    for (const step of ['Choose room', 'Review details', 'Pay securely', 'Confirmed']) {
      expect(screen.getByText(step)).toBeInTheDocument()
    }
    expect(screen.getByText('Review details').closest('li')).toHaveAttribute('aria-current', 'step')
    expect(screen.getByText('Done')).toBeInTheDocument()
    expect(screen.getByText('Now')).toBeInTheDocument()
    expect(screen.getByText('Gateway page')).toBeInTheDocument()
  })

  it('shows who is staying, the stay and the total', async () => {
    stubBooking(booking())
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    expect(await screen.findByText('Ada Traveller')).toBeInTheDocument()
    expect(screen.getByText('Full name')).toBeInTheDocument()
    expect(screen.getByText('Email for confirmation')).toBeInTheDocument()
    expect(screen.queryByText('How payment works')).not.toBeInTheDocument()
    expect(screen.getByText('ada@example.com')).toBeInTheDocument()
    expect(screen.getByText(/20 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/23 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/3 nights · Double Room/)).toBeInTheDocument()
    expect(screen.getByText(/EUR\s*300\.00/)).toBeInTheDocument()
  })

  it('says until when the price is held', async () => {
    const held = booking()
    stubBooking(held)
    renderPage()
    await screen.findByRole('heading', { name: 'Book Casa do Mercado' })

    const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' }).format(
      new Date(held.expiresAt),
    )
    expect(screen.getByText(new RegExp(`Price held until ${time}`))).toBeInTheDocument()
  })

  const COMPLETE_PROFILE: Partial<UserResponse> = {
    phoneNumber: '+905350000000',
    identityNumber: '74300864791',
    address: 'Bagdat Cad. No:1',
    city: 'Istanbul',
    country: 'Turkey',
    paymentProfileComplete: true,
  }

  const PAYMENT_PAGE = 'http://localhost:5173/mock-payment/mock-abc'

  /** As `stubBooking`, with an answer for starting the payment. */
  function stubPayment(answer: () => Response) {
    const base = stubBooking(booking(), COMPLETE_PROFILE).getMockImplementation()!
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
      if (new URL(String(input)).pathname === '/api/v1/bookings/7/payments') {
        return Promise.resolve(answer())
      }
      return base(input, init)
    })
    vi.stubGlobal('fetch', fetchMock)
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    return { fetchMock, assign }
  }

  it('keeps payment closed until the billing details are complete', async () => {
    stubBooking(booking())
    renderPage()
    await screen.findByText('Complete your billing details to continue')

    expect(payButton()).toBeDisabled()
    expect(screen.queryByText('Payment is not available yet')).not.toBeInTheDocument()
  })

  it('starts the payment and sends the browser to the gateway page', async () => {
    const user = userEvent.setup()
    const { fetchMock, assign } = stubPayment(() =>
      jsonResponse({ paymentId: 5, status: 'PENDING', paymentPageUrl: PAYMENT_PAGE }, 201),
    )
    renderPage()
    await screen.findByText(/74300864791/)

    await user.click(payButton()!)

    await waitFor(() => expect(assign).toHaveBeenCalledWith(PAYMENT_PAGE))
    const start = fetchMock.mock.calls.find(([url]) =>
      String(url).endsWith('/api/v1/bookings/7/payments'),
    )
    expect(start?.[1]?.method).toBe('POST')
  })

  it('shows why the payment could not start and lets the traveller try again', async () => {
    const user = userEvent.setup()
    const { assign } = stubPayment(() =>
      jsonResponse(null, 502, 'The payment provider is not available'),
    )
    renderPage()
    await screen.findByText(/74300864791/)

    await user.click(payButton()!)

    expect(await screen.findByText('The payment provider is not available')).toBeInTheDocument()
    expect(payButton()).toBeEnabled()
    expect(assign).not.toHaveBeenCalled()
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

  it('returns an expired package booking to its package departure options', async () => {
    stubBooking(
      booking({
        itemType: 'PACKAGE',
        packageId: 12,
        externalOfferId: null,
        snapshotDetails: { packageTitle: 'Rome in four days', city: 'Rome' },
        expiresAt: new Date(Date.now() - 1000).toISOString(),
      }),
    )
    renderPage()

    expect(await screen.findByText(/This departure may no longer be available/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Choose a package departure' })).toHaveAttribute(
      'href',
      '/packages/12',
    )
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

  it('requires inline billing details when missing and saves them directly to /users/me', async () => {
    const user = userEvent.setup()
    stubBooking(booking())
    renderPage()

    expect(
      await screen.findByText('Complete your billing details to continue'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save billing details' }))
    expect(await screen.findByText('Phone number is required for payment')).toBeInTheDocument()
    expect(screen.getByText('Identity number is required for payment')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/Phone number/i), '+905350000000')
    await user.type(screen.getByLabelText(/Identity number/i), '74300864791')
    await user.type(screen.getByLabelText(/Address/i), 'Bagdat Cad. No:1')
    await user.type(screen.getByLabelText(/City/i), 'Istanbul')
    await user.type(screen.getByLabelText(/Country/i), 'Turkey')
    await user.click(screen.getByRole('button', { name: 'Save billing details' }))

    await waitFor(() => {
      expect(screen.getByText(/74300864791/)).toBeInTheDocument()
    })
    expect(screen.getByText(/Bagdat Cad\. No:1, Istanbul, Turkey/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Edit billing details' })).toBeInTheDocument()
  })

  it('shows the saved billing summary when profile details are already complete', async () => {
    stubBooking(booking(), {
      phoneNumber: '+905350000000',
      identityNumber: '74300864791',
      address: 'Bagdat Cad. No:1',
      city: 'Istanbul',
      country: 'Turkey',
      paymentProfileComplete: true,
    })
    renderPage()

    expect(await screen.findByText(/74300864791/)).toBeInTheDocument()
    expect(screen.getByText(/Bagdat Cad\. No:1, Istanbul, Turkey/)).toBeInTheDocument()
    expect(screen.queryByText('Complete your billing details to continue')).not.toBeInTheDocument()
  })
})
