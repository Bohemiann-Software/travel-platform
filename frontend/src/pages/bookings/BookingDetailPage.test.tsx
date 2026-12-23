import { render, screen, waitFor, within } from '@testing-library/react'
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
    // a paid booking can be cancelled too (the dialog tells what comes back)
    expect(cancelButton()).toBeInTheDocument()
  })

  it('shows a booking that was saved without a snapshot', async () => {
    stubApi(() => jsonResponse(booking({ snapshotDetails: null })))
    renderPage()

    expect(await screen.findByText('Hotel booking')).toBeInTheDocument()
  })

  it('shows the booked return flight from the saved snapshot', async () => {
    const savedBooking = booking({
      itemType: 'PACKAGE', packageId: 5,
      snapshotDetails: {
        packageTitle: 'Lisbon trip', route: 'JFK → LIS', flightNumbers: 'US1',
        adultCount: 2, childCount: 1,
        returnRoute: 'LIS → JFK', returnFlightNumbers: 'US2', returnFlightDepartureAt: '2099-03-19T15:00:00',
      },
    })
    vi.stubGlobal('fetch', vi.fn((input: RequestInfo | URL) => {
      const path = new URL(String(input)).pathname
      return Promise.resolve(path === '/api/v1/bookings/7' ? jsonResponse(savedBooking) : jsonResponse({
        id: 5, title: 'Lisbon trip', destination: 'Lisbon', durationDays: 4, pricePerPerson: 100,
        currency: 'EUR', flights: [], hotels: [], activities: [],
      }))
    }))
    renderPage()
    expect(await screen.findByText(/LIS → JFK · US2 · 2099-03-19 15:00:00/)).toBeInTheDocument()
    expect(screen.getByText('2 adults · 1 child')).toBeInTheDocument()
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

/** The server's answer to "what would cancelling do?" for the dialog. */
function preview(overrides: Record<string, unknown> = {}) {
  return { cancellable: true, paid: true, refundAmount: 300, currency: 'EUR', ...overrides }
}

/**
 * A paid booking: GET reads it (cancelled once the POST has gone through), the preview path answers with
 * `previewAnswer`, and the cancel POST answers with `cancelAnswer`.
 */
function stubPaidApi(previewAnswer: () => Response, cancelAnswer?: () => Response) {
  let cancelled = false
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const path = new URL(String(url)).pathname
    if (init?.method === 'POST') {
      const answer = cancelAnswer ? cancelAnswer() : jsonResponse(booking({ status: 'CANCELLED' }))
      cancelled = answer.ok
      return Promise.resolve(answer)
    }
    if (path.endsWith('/cancellation-preview')) {
      return Promise.resolve(previewAnswer())
    }
    return Promise.resolve(
      jsonResponse(
        cancelled
          ? booking({ status: 'CANCELLED', cancelledAt: '2026-12-21T09:00:00' })
          : booking(),
      ),
    )
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const previewCalls = (fetchMock: ReturnType<typeof vi.fn>) =>
  fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/cancellation-preview'))

const dialogConfirm = () =>
  Array.from(screen.getByRole('dialog').querySelectorAll('button')).find(
    (button) => button.textContent === 'Cancel booking',
  )

describe('BookingDetailPage: cancelling a paid booking', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('asks the server what cancelling does and says how much is refunded', async () => {
    const fetchMock = stubPaidApi(() => jsonResponse(preview()))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)

    const dialog = screen.getByRole('dialog')
    expect(await within(dialog).findByText(/will be refunded to your card/)).toHaveTextContent(
      /EUR\s*300\.00/,
    )
    expect(within(dialog).queryByText(/Nothing has been paid/)).not.toBeInTheDocument()
    expect(new URL(String(previewCalls(fetchMock)[0][0])).pathname).toBe(
      '/api/v1/bookings/7/cancellation-preview',
    )
  })

  it('with a penalty it says how much is refunded and that the rest is kept', async () => {
    stubPaidApi(() => jsonResponse(preview({ refundAmount: 260 })))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)

    const message = await within(screen.getByRole('dialog')).findByText(/kept/)
    expect(message).toHaveTextContent(/EUR\s*260\.00/)
    expect(message).toHaveTextContent(/EUR\s*300\.00/)
  })

  it('says plainly when nothing comes back', async () => {
    stubPaidApi(() => jsonResponse(preview({ refundAmount: 0 })))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)

    expect(
      await within(screen.getByRole('dialog')).findByText(/will not get a refund/),
    ).toBeInTheDocument()
  })

  it('offers no confirm button when the booking can no longer be cancelled', async () => {
    stubPaidApi(() => jsonResponse(preview({ cancellable: false, refundAmount: 0 })))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)

    const dialog = screen.getByRole('dialog')
    expect(await within(dialog).findByText(/can no longer be cancelled/)).toBeInTheDocument()
    expect(dialogConfirm()).toBeUndefined()
  })

  it('cancels after confirming, says the refund goes back, and shows the booking as cancelled', async () => {
    const fetchMock = stubPaidApi(() => jsonResponse(preview()))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)
    await screen.findByText(/will be refunded to your card/)
    await user.click(dialogConfirm()!)

    expect(
      await screen.findByText('Booking cancelled. Any refund is sent back to your card.'),
    ).toBeInTheDocument()
    expect(await screen.findByText('Cancelled')).toBeInTheDocument()
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!
    expect(new URL(String(post[0])).pathname).toBe('/api/v1/bookings/7/cancel')
  })

  it('shows the server message and reads the booking again when the cancellation is refused', async () => {
    const fetchMock = stubPaidApi(
      () => jsonResponse(preview()),
      () => jsonResponse(null, 409, 'This booking can no longer be cancelled'),
    )
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    const readsBefore = fetchMock.mock.calls.length
    await user.click(cancelButton()!)
    await screen.findByText(/will be refunded to your card/)
    await user.click(dialogConfirm()!)

    expect(await screen.findByText('This booking can no longer be cancelled')).toBeInTheDocument()
    await waitFor(() => expect(fetchMock.mock.calls.length).toBeGreaterThan(readsBefore + 2))
    expect(screen.getByText('Confirmed')).toBeInTheDocument()
  })

  it('shows an error and no confirm button when the preview cannot be read', async () => {
    stubPaidApi(() => jsonResponse(null, 500, 'Something went wrong'))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Confirmed')
    await user.click(cancelButton()!)

    expect(await screen.findByText('Something went wrong')).toBeInTheDocument()
    expect(dialogConfirm()).toBeUndefined()
  })

  it('does not ask for a preview for a booking that is still unpaid', async () => {
    const fetchMock = stubApi(() => jsonResponse(PAYABLE))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('Pending payment')
    await user.click(screen.getByRole('button', { name: 'Cancel booking' }))

    expect(within(screen.getByRole('dialog')).getByText(/Nothing has been paid/)).toBeInTheDocument()
    expect(previewCalls(fetchMock)).toHaveLength(0)
  })
})
