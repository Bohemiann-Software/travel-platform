import type { Booking } from '../../api/bookings'

/** The bookings in the order the traveller just gave them (booking ids, first one on top); the server keeps it. */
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
