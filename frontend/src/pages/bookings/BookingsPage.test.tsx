import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import { ToastProvider } from '../../components'
import { BookingsPage } from './BookingsPage'

vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ isAuthenticated: true, user: { id: 7 } }) }))

/** Stays far in the future and far in the past, so the tests do not depend on today. */
function booking(id: number, overrides: Partial<Booking> = {}): Booking {
  return {
    id,
    bookingNumber: `PRN-000${id}`,
    itemType: 'HOTEL',
    hotelId: null,
    packageId: null,
    externalOfferId: 'offer-1',
    status: 'CONFIRMED',
    travelerCount: 2,
    serviceStartDate: '2099-03-16',
    serviceEndDate: '2099-03-19',
    totalAmount: 100 * id,
    currency: 'EUR',
    snapshotDetails: { hotelName: `Hotel ${id}`, roomName: 'Double Room', nights: 3 },
    expiresAt: '2099-01-01T00:00:00Z',
    cancelledAt: null,
    createdAt: '2026-12-10T12:00:00',
    ...overrides,
  }
}

const PAYABLE = booking(1, { status: 'PENDING_PAYMENT' })
const CONFIRMED = booking(2)
const PAST = booking(3, {
  status: 'COMPLETED',
  serviceStartDate: '2020-09-20',
  serviceEndDate: '2020-09-23',
})
const PAST_LINKED = booking(6, {
  status: 'COMPLETED',
  hotelId: 9,
  serviceStartDate: '2020-09-20',
  serviceEndDate: '2020-09-23',
  snapshotDetails: { hotelName: 'Hotel 6', source: 'LITEAPI', externalId: 'lp 6' },
})
const PAST_PACKAGE = booking(8, {
  itemType: 'PACKAGE',
  status: 'COMPLETED',
  hotelId: null,
  packageId: 12,
  externalOfferId: null,
  serviceStartDate: '2020-09-20',
  serviceEndDate: '2020-09-23',
})
const PAST_REVIEWED = booking(9, {
  status: 'COMPLETED',
  hotelId: 10,
  serviceStartDate: '2020-09-20',
  serviceEndDate: '2020-09-23',
  snapshotDetails: { hotelName: 'Hotel 9', source: 'LITEAPI', externalId: 'lp9' },
})
const UPCOMING_LINKED = booking(7, {
  hotelId: 9,
  snapshotDetails: { hotelName: 'Hotel 7', source: 'LITEAPI', externalId: 'lp7' },
})
const CANCELLED = booking(4, { status: 'CANCELLED', snapshotDetails: null })
const LAPSED = booking(5, { status: 'PENDING_PAYMENT', expiresAt: '2020-01-01T00:00:00Z' })

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

/** GET returns the next list in turn (the last one repeats); POST answers with `cancel`. */
function stubApi(
  lists: Booking[][],
  cancel: () => Response = () => jsonResponse({ ...PAYABLE, status: 'CANCELLED' }),
) {
  let reads = 0
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (String(url).includes('/reviews/eligibility')) {
      // the traveller wrote a review of hotel 10 only
      const mine = String(url).includes('hotelId=10')
      return Promise.resolve(
        jsonResponse({
          eligible: !mine,
          bookingId: 6,
          reason: mine ? 'ALREADY_REVIEWED' : null,
          myReview: mine ? { id: 1, rating: 5, comment: 'Great' } : null,
        }),
      )
    }
    if (init?.method === 'POST') return Promise.resolve(cancel())
    return Promise.resolve(jsonResponse(lists[Math.min(reads++, lists.length - 1)]))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function posts(fetchMock: ReturnType<typeof stubApi>) {
  return fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST')
}

function renderPage() {
  return render(
    <MemoryRouter>
      <ToastProvider>
        <BookingsPage />
      </ToastProvider>
    </MemoryRouter>,
  )
}

async function row(reference: string) {
  const cell = await screen.findByText(reference)
  return within(cell.closest('li') as HTMLElement)
}

const references = () => screen.queryAllByText(/^PRN-/).map((cell) => cell.textContent)

describe('BookingsPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('lists the bookings with their date, name, reference, status and amount', async () => {
    stubApi([[PAYABLE, CANCELLED]])
    renderPage()

    const first = await row('PRN-0001')
    expect(first.getByText('16 Mar 2099')).toBeInTheDocument()
    expect(first.getByText('Hotel 1')).toBeInTheDocument()
    expect(first.getByText('3 nights · Double Room')).toBeInTheDocument()
    expect(first.getByText('Pending payment')).toBeInTheDocument()
    expect(first.getByText(/EUR\s*100\.00/)).toBeInTheDocument()
    // saved without a snapshot
    expect((await row('PRN-0004')).getByText('Hotel booking')).toBeInTheDocument()
  })

  it('says by when a waiting booking has to be paid, and nothing once that time passed', async () => {
    stubApi([[booking(1, { status: 'PENDING_PAYMENT', expiresAt: '2099-03-15T12:00:00Z' }), LAPSED]])
    renderPage()

    expect(await screen.findByText(/Pay by 15 Mar\D+\d\d:00/)).toBeInTheDocument()
    expect(screen.getAllByText(/Pay by/)).toHaveLength(1)
  })

  it('does not promise 24 hours when a payment time ran out, as packages are held for less', async () => {
    stubApi([[booking(1, { status: 'EXPIRED', statusReason: 'PAYMENT_TIME_EXPIRED' })]])
    renderPage()

    expect(await screen.findByText('The time to pay ran out.')).toBeInTheDocument()
  })

  it('opens the actions of a booking when its row is pressed', async () => {
    stubApi([[PAYABLE, CANCELLED]])
    renderPage()

    const head = (await screen.findByText('PRN-0001')).closest('button') as HTMLElement
    expect(head).toHaveAttribute('aria-expanded', 'false')
    const user = userEvent.setup()
    await user.click(head)
    expect(head).toHaveAttribute('aria-expanded', 'true')
    await user.click(head)
    expect(head).toHaveAttribute('aria-expanded', 'false')
  })

  it('puts a paid booking on the calendar of the home page and takes it off again', async () => {
    stubApi([[PAYABLE, CONFIRMED]])
    const user = userEvent.setup()
    renderPage()

    // a booking that is still waiting for payment is not a plan yet
    expect((await row('PRN-0001')).queryByRole('button', { name: 'Add to calendar' })).toBeNull()

    const paid = await row('PRN-0002')
    await user.click(paid.getByRole('button', { name: 'Add to calendar' }))
    expect(paid.getByRole('button', { name: 'Added ✓' })).toHaveAttribute('aria-pressed', 'true')
    expect(JSON.parse(window.localStorage.getItem('travel-platform.calendar.7') ?? '[]')).toEqual(['booking:2'])

    await user.click(paid.getByRole('button', { name: 'Added ✓' }))
    expect(paid.getByRole('button', { name: 'Add to calendar' })).toHaveAttribute('aria-pressed', 'false')
    expect(JSON.parse(window.localStorage.getItem('travel-platform.calendar.7') ?? '[]')).toEqual([])
  })

  it('counts each group and shows only the chosen one', async () => {
    stubApi([[PAYABLE, CONFIRMED, PAST, CANCELLED]])
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('PRN-0001')

    const filters = within(screen.getByRole('group', { name: 'Filter bookings' }))
    expect(filters.getByRole('button', { name: /All\s*· 4/ })).toHaveAttribute('aria-pressed', 'true')

    await user.click(filters.getByRole('button', { name: /Upcoming\s*· 2/ }))
    expect(references()).toEqual(['PRN-0001', 'PRN-0002'])
    await user.click(filters.getByRole('button', { name: /Past\s*· 1/ }))
    expect(references()).toEqual(['PRN-0003'])
    await user.click(filters.getByRole('button', { name: /Cancelled and expired\s*· 1/ }))
    expect(references()).toEqual(['PRN-0004'])
  })

  it('links a finished hotel or package stay to the reviews of its page, and nothing else', async () => {
    stubApi([[PAST_LINKED, PAST_PACKAGE, UPCOMING_LINKED, PAST]])
    renderPage()

    expect(
      (await row('PRN-0006')).getByRole('link', { name: 'Write a review' }),
    ).toHaveAttribute('href', '/hotels/LITEAPI/lp%206#reviews')
    expect(
      (await row('PRN-0008')).getByRole('link', { name: 'Write a review' }),
    ).toHaveAttribute('href', '/packages/12#reviews')
    // not finished yet, or not linked to a hotel record
    for (const reference of ['PRN-0007', 'PRN-0003']) {
      expect((await row(reference)).queryByRole('link', { name: 'Write a review' })).toBeNull()
    }
  })

  it('offers payment and cancelling only while a booking can still be paid', async () => {
    stubApi([[PAYABLE, CONFIRMED, LAPSED]])
    renderPage()

    const payable = await row('PRN-0001')
    expect(payable.getByRole('link', { name: 'Pay now' })).toHaveAttribute('href', '/checkout/1')
    expect(payable.getByRole('button', { name: 'Cancel' })).toBeInTheDocument()

    for (const reference of ['PRN-0002', 'PRN-0005']) {
      const other = await row(reference)
      expect(other.getByRole('link', { name: 'Details' })).toHaveAttribute(
        'href',
        `/bookings/${reference.slice(-1)}`,
      )
      expect(other.queryByRole('link', { name: 'Pay now' })).not.toBeInTheDocument()
      expect(other.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
    }
  })

  it('cancels after confirmation and reads the list again', async () => {
    const fetchMock = stubApi([[PAYABLE], [{ ...PAYABLE, status: 'CANCELLED' }]])
    const user = userEvent.setup()
    renderPage()

    await user.click((await row('PRN-0001')).getByRole('button', { name: 'Cancel' }))
    const dialog = within(screen.getByRole('dialog'))
    expect(posts(fetchMock)).toHaveLength(0)
    await user.click(dialog.getByRole('button', { name: 'Cancel booking' }))

    // scoped to the row: the filter chip is also called "Cancelled"
    const cancelled = await row('PRN-0001')
    expect(await cancelled.findByText('Cancelled')).toBeInTheDocument()
    expect(posts(fetchMock)).toHaveLength(1)
    expect(new URL(String(posts(fetchMock)[0][0])).pathname).toBe('/api/v1/bookings/1/cancel')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('does nothing when the traveller keeps the booking', async () => {
    const fetchMock = stubApi([[PAYABLE]])
    const user = userEvent.setup()
    renderPage()

    await user.click((await row('PRN-0001')).getByRole('button', { name: 'Cancel' }))
    await user.click(screen.getByRole('button', { name: 'Keep my booking' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(posts(fetchMock)).toHaveLength(0)
  })

  it('explains a refused cancellation and shows the new state', async () => {
    stubApi([[PAYABLE], [{ ...PAYABLE, status: 'CONFIRMED' }]], () =>
      jsonResponse(null, 409, 'Only bookings waiting for payment can be cancelled'),
    )
    const user = userEvent.setup()
    renderPage()

    await user.click((await row('PRN-0001')).getByRole('button', { name: 'Cancel' }))
    await user.click(screen.getByRole('button', { name: 'Cancel booking' }))

    expect(
      await screen.findByText('Only bookings waiting for payment can be cancelled'),
    ).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('Confirmed')).toBeInTheDocument())
  })

  it('deletes a finished booking after confirmation and reads the list again', async () => {
    const fetchMock = stubApi([[PAST, CONFIRMED], [CONFIRMED]], () => jsonResponse(null, 200, 'Booking removed'))
    const user = userEvent.setup()
    renderPage()

    expect((await row('PRN-0002')).queryByRole('button', { name: 'Delete' })).toBeNull()
    await user.click((await row('PRN-0003')).getByRole('button', { name: 'Delete' }))
    const dialog = within(screen.getByRole('dialog'))
    await user.click(dialog.getByRole('button', { name: 'Delete booking' }))

    await waitFor(() => expect(references()).toEqual(['PRN-0002']))
    const calls = fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE')
    expect(calls).toHaveLength(1)
    expect(new URL(String(calls[0][0])).pathname).toBe('/api/v1/bookings/3')
  })

  it('lets the traveller move a booking up and down and saves the order', async () => {
    const fetchMock = stubApi([[PAYABLE, CONFIRMED, PAST]])
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('PRN-0001')
    expect(references()).toEqual(['PRN-0001', 'PRN-0002', 'PRN-0003'])

    await user.click((await row('PRN-0003')).getByRole('button', { name: 'Move up' }))
    expect(references()).toEqual(['PRN-0001', 'PRN-0003', 'PRN-0002'])
    expect((await row('PRN-0001')).getByRole('button', { name: 'Move up' })).toBeDisabled()

    const saves = fetchMock.mock.calls.filter(([, init]) => init?.method === 'PUT')
    expect(saves).toHaveLength(1)
    expect(new URL(String(saves[0][0])).pathname).toBe('/api/v1/bookings/order')
    expect(JSON.parse(String(saves[0][1]?.body))).toEqual({ bookingIds: [1, 3, 2] })
  })

  it('points a traveller without bookings to the hotel search', async () => {
    stubApi([[]])
    renderPage()

    expect(await screen.findByText('No bookings yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Search stays' })).toHaveAttribute('href', '/hotels')
  })

  it('offers to edit the review of a stay that was reviewed, and no longer shows the write link on its row', async () => {
    stubApi([[PAST_REVIEWED, PAST_PACKAGE]])
    const user = userEvent.setup()
    renderPage()

    const reviewedRow = await row('PRN-0009')
    // the package booking was not reviewed: its link stays on the row
    const open = await row('PRN-0008')
    expect(open.getByRole('link', { name: 'Write a review' })).toHaveAttribute('href', '/packages/12#reviews')

    await waitFor(() => expect(reviewedRow.getByRole('link', { name: 'Edit review' })).toBeInTheDocument())
    expect(reviewedRow.getByRole('link', { name: 'Edit review' })).toHaveAttribute('href', '/hotels/LITEAPI/lp9#reviews')
    expect(reviewedRow.queryByRole('link', { name: 'Write a review' })).toBeNull()
    const item = (await screen.findByText('PRN-0009')).closest('li') as HTMLElement
    expect(item.className).not.toContain('has-review')
    expect((await screen.findByText('PRN-0008')).closest('li')?.className).toContain('has-review')

    await user.click(within(item).getByRole('button', { name: /PRN-0009/ }))
    expect(item.className).toContain('is-open')
  })
})
