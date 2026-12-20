import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import type { TripResponse } from '../../api/trips'
import { amountDue, confirmParts, replaceParam, tripParts } from './trip-booking'

const flightDraft = {
  lines: [{ day: 5, id: 12 }],
  itemType: 'FLIGHT',
  externalOfferId: 'off_1',
  travelerCount: 2,
  serviceStartDate: '2027-01-20',
  serviceEndDate: '2027-01-24',
  totalAmount: 300,
  currency: 'EUR',
  snapshotDetails: { flightName: 'Flight IST → LIS · TAP', route: 'IST → LIS' },
}
const hotelDraft = {
  itemType: 'HOTEL',
  externalOfferId: 'rate_1',
  travelerCount: 2,
  serviceStartDate: '2027-01-20',
  serviceEndDate: '2027-01-24',
  totalAmount: 480,
  currency: 'EUR',
  snapshotDetails: { hotelName: 'Hotel del Corso' },
}

function trip(bookingIds: { flight?: number; hotel?: number } = {}): TripResponse {
  const item = (id: number, itemType: 'FLIGHT' | 'HOTEL', draft: object | null, bookingId?: number) => ({
    id,
    itemType,
    bookingId: bookingId ?? null,
    hotelId: null,
    activityId: null,
    title: itemType === 'FLIGHT' ? 'Flight IST → LIS · TAP' : 'Hotel Hotel del Corso',
    startTime: null,
    notes: 'details',
    bookingDraft: draft ? JSON.stringify(draft) : null,
    position: 0,
  })
  return {
    id: 4,
    title: 'Trip to Lisbon',
    destination: 'Lisbon',
    startDate: '2027-01-20',
    endDate: '2027-01-24',
    days: [
      { id: 1, dayNumber: 1, dayDate: '2027-01-20', items: [item(11, 'FLIGHT', flightDraft, bookingIds.flight), item(13, 'HOTEL', hotelDraft, bookingIds.hotel)] },
      { id: 5, dayNumber: 5, dayDate: '2027-01-24', items: [item(12, 'FLIGHT', null)] },
    ],
  }
}

function booking(id: number, status: Booking['status'], totalAmount: number): Booking {
  return {
    id,
    bookingNumber: `PRN-${id}`,
    itemType: 'FLIGHT',
    hotelId: null,
    packageId: null,
    externalOfferId: null,
    status,
    travelerCount: 2,
    serviceStartDate: '2027-01-20',
    serviceEndDate: '2027-01-24',
    totalAmount,
    currency: 'EUR',
    snapshotDetails: null,
    expiresAt: '2027-01-01T10:00:00Z',
    cancelledAt: null,
    createdAt: '2026-12-19T10:00:00Z',
  }
}

describe('tripParts', () => {
  it('lists the flight and the stay, and leaves the way back of the flight out', () => {
    const parts = tripParts(trip(), [])
    expect(parts.map((part) => [part.kind, part.state, part.amount])).toEqual([
      ['FLIGHT', 'planned', 300],
      ['HOTEL', 'planned', 480],
    ])
  })

  it('takes the state and the money from the booking', () => {
    const parts = tripParts(trip({ flight: 7, hotel: 8 }), [booking(7, 'PENDING_PAYMENT', 310), booking(8, 'EXPIRED', 480)])
    expect(parts.map((part) => [part.state, part.amount])).toEqual([
      ['pending', 310],
      ['expired', 480],
    ])
  })
})

describe('amountDue', () => {
  it('adds up what is still open and ignores what is paid', () => {
    const parts = tripParts(trip({ flight: 7 }), [booking(7, 'CONFIRMED', 300)])
    expect(amountDue(parts)).toEqual({ amount: 480, currency: 'EUR' })
  })

  it('has nothing due when all is paid', () => {
    const parts = tripParts(trip({ flight: 7, hotel: 8 }), [booking(7, 'CONFIRMED', 300), booking(8, 'CONFIRMED', 480)])
    expect(amountDue(parts)).toBeNull()
  })
})

describe('replaceParam', () => {
  it('names the item and the other lines of the flight, day and id', () => {
    const [flight] = tripParts(trip(), [])
    expect(replaceParam(flight)).toBe('1:11,5:12')
  })
})

describe('confirmParts', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('books every part that has no booking and ties the booking to its item', async () => {
    const calls: { method: string; path: string; body: unknown }[] = []
    let next = 100
    vi.stubGlobal(
      'fetch',
      vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
        const { pathname } = new URL(String(input))
        calls.push({ method: init?.method ?? 'GET', path: pathname, body: init?.body ? JSON.parse(String(init.body)) : undefined })
        const data = pathname.endsWith('/bookings') ? { ...booking(next++, 'PENDING_PAYMENT', 1) } : { id: 1 }
        return Promise.resolve(
          new Response(JSON.stringify({ success: true, message: 'ok', data }), {
            status: 200,
            headers: { 'Content-Type': 'application/json' },
          }),
        )
      }),
    )
    const t = trip()

    const made = await confirmParts(t, tripParts(t, []))

    expect(made.map((item) => item.id)).toEqual([100, 101])
    const posts = calls.filter((call) => call.path.endsWith('/bookings'))
    expect(posts.map((call) => (call.body as { itemType: string }).itemType)).toEqual(['FLIGHT', 'HOTEL'])
    const ties = calls.filter((call) => call.method === 'PUT')
    expect(ties.map((call) => [call.path, (call.body as { bookingId: number }).bookingId])).toEqual([
      ['/api/v1/trips/4/days/1/items/11', 100],
      ['/api/v1/trips/4/days/1/items/13', 101],
    ])
  })
})
