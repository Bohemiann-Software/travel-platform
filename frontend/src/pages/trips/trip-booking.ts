import { cancelBooking, createBooking, listBookings, type Booking, type CreateBookingRequest } from '../../api/bookings'
import {
  removeItineraryItem,
  updateItineraryItem,
  type ItineraryItemResponse,
  type TripDayResponse,
  type TripResponse,
} from '../../api/trips'

/** Where one flight or stay of a trip stands, in the words of the trip pages. */
export type PartState = 'planned' | 'pending' | 'paid' | 'expired' | 'cancelled'

export interface TripPart {
  item: ItineraryItemResponse
  day: TripDayResponse
  kind: 'FLIGHT' | 'HOTEL'
  draft: CreateBookingRequest | null
  booking: Booking | null
  state: PartState
  /** The money of this part: the booking's when there is one, else the draft's. */
  amount: number | null
  currency: string | null
}

export const PART_STATE_LABELS: Record<PartState, string> = {
  planned: 'Not confirmed',
  pending: 'Pending payment',
  paid: 'Paid',
  expired: 'Expired',
  cancelled: 'Cancelled',
}

function readDraft(item: ItineraryItemResponse): CreateBookingRequest | null {
  if (!item.bookingDraft) return null
  try {
    const parsed = JSON.parse(item.bookingDraft) as CreateBookingRequest
    return parsed && typeof parsed.totalAmount === 'number' ? parsed : null
  } catch {
    return null
  }
}

function stateOf(booking: Booking | null): PartState {
  if (!booking) return 'planned'
  switch (booking.status) {
    case 'PENDING_PAYMENT':
      return 'pending'
    case 'CONFIRMED':
    case 'COMPLETED':
      return 'paid'
    case 'EXPIRED':
      return 'expired'
    default:
      return 'cancelled'
  }
}

/**
 * The flights and stays of a trip. A flight that goes there and back is two items with one draft on the first:
 * the other one is a line of the same flight, not a part of its own. Plain planning items (notes, activities,
 * items typed by hand) have no draft, so they are not parts.
 */
export function tripParts(trip: TripResponse, bookings: Booking[]): TripPart[] {
  const byId = new Map(bookings.map((booking) => [booking.id, booking]))
  const parts: TripPart[] = []
  for (const day of trip.days) {
    for (const item of day.items) {
      if (item.itemType !== 'FLIGHT' && item.itemType !== 'HOTEL') continue
      const draft = readDraft(item)
      const booking = item.bookingId ? (byId.get(item.bookingId) ?? null) : null
      // an item put there by hand (even one tied to a booking) is not part of the summary
      if (!draft) continue
      parts.push({
        item,
        day,
        kind: item.itemType,
        draft,
        booking,
        state: stateOf(booking),
        amount: booking ? booking.totalAmount : (draft?.totalAmount ?? null),
        currency: booking ? booking.currency : (draft?.currency ?? null),
      })
    }
  }
  return parts
}

/** Parts that still need money, and the sum of them (only when they share one currency). */
export function amountDue(parts: TripPart[]): { amount: number; currency: string } | null {
  const open = parts.filter((part) => part.state === 'pending' || part.state === 'planned')
  const currencies = new Set(open.map((part) => part.currency))
  if (open.length === 0 || currencies.size !== 1) return null
  return {
    amount: open.reduce((sum, part) => sum + (part.amount ?? 0), 0),
    currency: [...currencies][0] as string,
  }
}

export function loadBookings(): Promise<Booking[]> {
  return listBookings()
    .then((list) => (Array.isArray(list) ? list : []))
    .catch(() => [])
}

/** Only a trip with a flight or stay that was confirmed has bookings to look up. */
export function hasBookedParts(trip: TripResponse): boolean {
  return trip.days.some((day) =>
    day.items.some((item) => item.bookingDraft && item.bookingId),
  )
}

/**
 * Confirm: makes a booking for every part that has none yet (or whose booking expired), and ties it to the item.
 * The bookings wait for payment; nothing is paid here. Returns the bookings that were made.
 */
export async function confirmParts(trip: TripResponse, parts: TripPart[]): Promise<Booking[]> {
  const made: Booking[] = []
  for (const part of parts) {
    if (!part.draft) continue
    if (part.state !== 'planned' && part.state !== 'expired') continue
    const booking = await createBooking(part.draft)
    await updateItineraryItem(trip.id, part.day.dayNumber, part.item.id, {
      itemType: part.item.itemType,
      bookingId: booking.id,
      hotelId: part.item.hotelId,
      activityId: part.item.activityId,
      title: part.item.title,
      startTime: part.item.startTime,
      notes: part.item.notes,
    })
    made.push(booking)
  }
  return made
}

const CHAIN_KEY = 'travel-platform.pay-chain'

/** The bookings of a trip still to pay, in order: after one is paid the result page offers the next. */
export function rememberPayChain(tripId: number, bookingIds: number[]): void {
  try {
    window.sessionStorage.setItem(CHAIN_KEY, JSON.stringify({ tripId, bookingIds }))
  } catch {
    // no storage: each booking is paid on its own
  }
}

export function readPayChain(): { tripId: number; bookingIds: number[] } | null {
  try {
    const raw = window.sessionStorage.getItem(CHAIN_KEY)
    return raw ? (JSON.parse(raw) as { tripId: number; bookingIds: number[] }) : null
  } catch {
    return null
  }
}

export function clearPayChain(): void {
  try {
    window.sessionStorage.removeItem(CHAIN_KEY)
  } catch {
    // nothing to clear
  }
}

/** The other lines of the same flight (the way back), as written by the draft. */
function linesOf(part: TripPart): { day: number; id: number }[] {
  try {
    const parsed = JSON.parse(part.item.bookingDraft ?? '{}') as { lines?: { day: number; id: number }[] }
    return Array.isArray(parsed.lines) ? parsed.lines : []
  } catch {
    return []
  }
}

/** "3:15,4:16" for the address of a search that replaces this part. */
export function replaceParam(part: TripPart): string {
  return [{ day: part.day.dayNumber, id: part.item.id }, ...linesOf(part)].map((line) => `${line.day}:${line.id}`).join(',')
}

/** Takes the lines of a part out of the trip (see replaceParam). A booking that still waits for payment is cancelled. */
export async function removeLines(tripId: number, lines: string): Promise<void> {
  for (const pair of lines.split(',')) {
    const [day, id] = pair.split(':').map(Number)
    if (day > 0 && id > 0) await removeItineraryItem(tripId, day, id).catch(() => undefined)
  }
}

export async function removePart(trip: TripResponse, part: TripPart): Promise<void> {
  if (part.booking && part.state === 'pending') await cancelBooking(part.booking.id)
  await removeLines(trip.id, replaceParam(part))
}
