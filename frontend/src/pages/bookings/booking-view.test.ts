import { describe, expect, it } from 'vitest'
import type { Booking } from '../../api/bookings'
import { bookingGroup, bookingSubtitle, bookingTitle, formatDate, isPayable } from './booking-view'

const TODAY = '2026-12-10'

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
    snapshotDetails: { hotelName: 'Casa do Mercado', roomName: 'Double Room', nights: 3 },
    expiresAt: '2026-12-10T12:30:00Z',
    cancelledAt: null,
    createdAt: '2026-12-10T12:00:00',
    ...overrides,
  }
}

describe('bookingTitle', () => {
  it('uses the hotel name saved with the booking', () => {
    expect(bookingTitle(booking())).toBe('Casa do Mercado')
  })

  it('uses the package title saved with the booking', () => {
    expect(
      bookingTitle(
        booking({
          itemType: 'PACKAGE',
          snapshotDetails: { packageTitle: 'Rome in four days' },
        }),
      ),
    ).toBe('Rome in four days')
  })

  it.each([
    ['HOTEL', 'Hotel booking'],
    ['FLIGHT', 'Flight booking'],
    ['PACKAGE', 'Package booking'],
  ] as const)('falls back to the item type for %s without a snapshot', (itemType, title) => {
    expect(bookingTitle(booking({ itemType, snapshotDetails: null }))).toBe(title)
  })
})

describe('bookingSubtitle', () => {
  it('shows the nights and the room', () => {
    expect(bookingSubtitle(booking())).toBe('3 nights · Double Room')
  })

  it('says "night" for one night', () => {
    expect(bookingSubtitle(booking({ snapshotDetails: { nights: 1 } }))).toBe('1 night')
  })

  it('is empty without a snapshot', () => {
    expect(bookingSubtitle(booking({ snapshotDetails: null }))).toBe('')
  })
})

describe('formatDate', () => {
  it('writes the day without shifting it between time zones', () => {
    expect(formatDate('2026-12-20')).toBe('20 Dec 2026')
  })
})

describe('bookingGroup', () => {
  it.each([
    ['PENDING_PAYMENT', '2026-12-23', 'upcoming'],
    ['CONFIRMED', '2026-12-23', 'upcoming'],
    // the stay that ends today is not over yet
    ['CONFIRMED', TODAY, 'upcoming'],
    ['CONFIRMED', '2026-12-09', 'past'],
    ['COMPLETED', '2026-12-09', 'past'],
    ['CANCELLED', '2026-12-23', 'cancelled'],
    ['EXPIRED', '2026-12-09', 'cancelled'],
    // never paid and already over: only "All" shows it
    ['PENDING_PAYMENT', '2026-12-09', null],
  ] as const)('%s ending %s is %s', (status, serviceEndDate, group) => {
    expect(bookingGroup(booking({ status, serviceEndDate }), TODAY)).toBe(group)
  })
})

describe('isPayable', () => {
  it('is true while the price hold runs', () => {
    expect(isPayable(booking(), new Date('2026-12-10T12:29:59Z'))).toBe(true)
  })

  it('is false from the moment the hold ends', () => {
    expect(isPayable(booking(), new Date('2026-12-10T12:30:00Z'))).toBe(false)
  })

  it('is false for a booking that is not waiting for payment', () => {
    expect(isPayable(booking({ status: 'CONFIRMED' }), new Date('2026-12-10T12:00:00Z'))).toBe(false)
  })
})
