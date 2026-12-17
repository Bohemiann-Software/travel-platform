/** How a booking is named, dated and grouped on the booking pages. */
import type { Booking } from '../../api/bookings'
import type { BookingItemType } from '../../api/types'

export type BookingGroup = 'upcoming' | 'past' | 'cancelled'

const FALLBACK_TITLES: Record<BookingItemType, string> = {
  HOTEL: 'Hotel booking',
  FLIGHT: 'Flight booking',
  PACKAGE: 'Package booking',
}

export function bookingTitle(booking: Booking): string {
  return (
    booking.snapshotDetails?.packageTitle ||
    booking.snapshotDetails?.hotelName ||
    FALLBACK_TITLES[booking.itemType]
  )
}

export function bookingSubtitle(booking: Booking): string {
  const { nights, roomName } = booking.snapshotDetails ?? {}
  const stay = nights ? `${nights} night${nights === 1 ? '' : 's'}` : ''
  return [stay, roomName].filter(Boolean).join(' · ')
}

/** `2026-12-20` becomes `20 Dec 2026`; read and written as UTC so the day cannot shift. */
export function formatDate(isoDate: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${isoDate}T00:00:00Z`))
}

/**
 * The filter a booking belongs to on My bookings, or null for one that only
 * "All" shows. `today` is `yyyy-mm-dd`, so the strings compare as dates.
 */
export function bookingGroup(booking: Booking, today: string): BookingGroup | null {
  const over = booking.serviceEndDate < today
  switch (booking.status) {
    case 'CANCELLED':
    case 'EXPIRED':
      return 'cancelled'
    case 'COMPLETED':
      return 'past'
    case 'CONFIRMED':
      return over ? 'past' : 'upcoming'
    case 'PENDING_PAYMENT':
      return over ? null : 'upcoming'
  }
}

/** The status alone is not enough: the backend marks an overdue booking EXPIRED only once a minute. */
export function isPayable(booking: Booking, now: Date): boolean {
  return booking.status === 'PENDING_PAYMENT' && new Date(booking.expiresAt) > now
}
