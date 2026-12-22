import type { Booking } from '../../api/bookings'

const ORDER_KEY = 'travel-platform.booking-order'

/** The order the traveller gave their bookings, kept in this browser (booking ids, first one on top). */
export function readOrder(): number[] {
  try {
    const parsed: unknown = JSON.parse(window.localStorage.getItem(ORDER_KEY) ?? '[]')
    return Array.isArray(parsed) ? parsed.filter((id): id is number => typeof id === 'number') : []
  } catch {
    return []
  }
}

export function writeOrder(ids: number[]): void {
  try {
    window.localStorage.setItem(ORDER_KEY, JSON.stringify(ids))
  } catch {
    // no storage: the order lasts until the page is left
  }
}

/** The bookings in the traveller's order; bookings without a place yet (new ones) stay first, newest first. */
export function inOrder(bookings: Booking[], order: number[]): Booking[] {
  const place = new Map(order.map((id, index) => [id, index]))
  const fresh = bookings.filter((booking) => !place.has(booking.id))
  const placed = bookings
    .filter((booking) => place.has(booking.id))
    .sort((a, b) => (place.get(a.id) ?? 0) - (place.get(b.id) ?? 0))
  return [...fresh, ...placed]
}

/** The order after `id` moved one step up or down among `visible` (the bookings the list shows now). */
export function moved(all: Booking[], visible: Booking[], id: number, step: -1 | 1): number[] {
  const ids = all.map((booking) => booking.id)
  const shown = visible.map((booking) => booking.id)
  const at = shown.indexOf(id)
  const neighbour = shown[at + step]
  if (at < 0 || neighbour === undefined) return ids
  const from = ids.indexOf(id)
  const to = ids.indexOf(neighbour)
  ids[from] = neighbour
  ids[to] = id
  return ids
}
