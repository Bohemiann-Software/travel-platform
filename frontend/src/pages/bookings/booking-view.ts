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
    booking.snapshotDetails?.flightName ||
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

/** When payment has to be made, in the reader's own time, e.g. `25 Dec, 20:43`. */
export function formatDeadline(instant: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(instant))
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

/**
 * Where a traveller writes the review of a finished stay: the reviews of the hotel or package page, so the
 * other reviews can be read first. The page is found from what the booking kept (provider and provider id
 * for a hotel, the package id) and is opened without dates, because a past stay has no offers to show.
 * Null when the stay is not finished, when it is not a hotel or package, or when the booking is not linked
 * to a local hotel or package record (the page could not take a review for it).
 */
export function reviewPath(booking: Booking, today: string): string | null {
  if (bookingGroup(booking, today) !== 'past') {
    return null
  }
  if (booking.itemType === 'HOTEL' && booking.hotelId != null) {
    const { source, externalId } = booking.snapshotDetails ?? {}
    return source && externalId
      ? `/hotels/${encodeURIComponent(source)}/${encodeURIComponent(externalId)}#reviews`
      : null
  }
  if (booking.itemType === 'PACKAGE' && booking.packageId != null) {
    return `/packages/${booking.packageId}#reviews`
  }
  return null
}

/** Why a booking expired, in words the traveller can act on. Null when it did not expire. */
export function expiredReason(booking: Booking): string | null {
  if (booking.status !== 'EXPIRED') return null
  switch (booking.statusReason) {
    case 'FLIGHT_UNAVAILABLE':
      return 'The flight is not available any more.'
    case 'HOTEL_UNAVAILABLE':
      return 'The stay is not available any more.'
    default:
      return 'The 24 hours to pay ran out.'
  }
}
