import type { Booking } from '../../api/bookings'
import { getPackageFlights, type PackageResponse } from '../../api/packages'

/** One thing that happens on one day of the holiday: a flight, a hotel check-in or out, an activity. */
export interface DayEntry {
  kind: 'flight' | 'hotel' | 'activity'
  /** "08:40" when the time is known. */
  time?: string
  title: string
  detail?: string
  /** Where the details of this entry are: its flight, its hotel or the package it belongs to. */
  link?: { to: string; label: string }
}

const DAY_MS = 24 * 60 * 60 * 1000

export function parseDay(value: string): number {
  return Date.parse(`${value}T00:00:00Z`)
}

export function formatIso(ms: number): string {
  return new Date(ms).toISOString().slice(0, 10)
}

export function addDays(value: string, days: number): string {
  return formatIso(parseDay(value) + days * DAY_MS)
}

export function daysBetween(from: string, to: string): number {
  return Math.round((parseDay(to) - parseDay(from)) / DAY_MS)
}

export function todayInIstanbul(): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Europe/Istanbul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date())
  const value = (type: string) => parts.find((part) => part.type === type)?.value
  return `${value('year')}-${value('month')}-${value('day')}`
}

/**
 * The package holiday the home page shows: the one that is going on today, otherwise the next one to start.
 * Only confirmed (or finished) package bookings count; the ones still waiting for payment are not a holiday yet.
 */
export function pickTrip(bookings: Booking[], today: string): Booking | null {
  const trips = bookings.filter(
    (booking) =>
      booking.itemType === 'PACKAGE' &&
      booking.packageId != null &&
      (booking.status === 'CONFIRMED' || booking.status === 'COMPLETED') &&
      booking.serviceEndDate >= today,
  )
  const active = trips
    .filter((booking) => booking.serviceStartDate <= today)
    .sort((first, second) => first.serviceEndDate.localeCompare(second.serviceEndDate))[0]
  if (active) return active
  return trips.sort((first, second) => first.serviceStartDate.localeCompare(second.serviceStartDate))[0] ?? null
}

export function timeOf(value?: string | null): string | undefined {
  const match = value?.match(/T(\d{2}:\d{2})/)
  return match?.[1]
}

export function dateOf(value?: string | null): string | undefined {
  return value && /^\d{4}-\d{2}-\d{2}/.test(value) ? value.slice(0, 10) : undefined
}

/** Everything the package puts on one date of the holiday that starts on `start` and ends on `end`. */
export function entriesForDay(
  packageItem: PackageResponse,
  start: string,
  end: string,
  date: string,
  link: DayEntry['link'] = { to: `/packages/${packageItem.id}`, label: 'Package details' },
): DayEntry[] {
  const dayNumber = daysBetween(start, date) + 1
  const lastDay = daysBetween(start, end) + 1
  if (dayNumber < 1 || dayNumber > lastDay) return []
  const entries: DayEntry[] = []

  getPackageFlights(packageItem).forEach((flight, index) => {
    // a flight with a known date is placed on it; otherwise the first flight goes out on day 1, the rest come home
    const flightDate = dateOf(flight.departureAt)
    const onThisDay = flightDate ? flightDate === date : index === 0 ? dayNumber === 1 : dayNumber === lastDay
    if (!onThisDay) return
    const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
    entries.push({
      kind: 'flight',
      time: timeOf(flight.departureAt),
      title: route ? `Flight ${route}` : 'Flight',
      detail: [flight.airline, flight.flightNumber].filter(Boolean).join(' ') || undefined,
    })
  })

  let checkIn = 1
  ;(packageItem.hotels ?? []).forEach((hotel) => {
    const checkOut = checkIn + hotel.nights
    const name = hotel.name ?? 'Hotel'
    if (dayNumber === checkIn) entries.push({ kind: 'hotel', title: `Check in · ${name}` })
    if (dayNumber === checkOut) entries.push({ kind: 'hotel', title: `Check out · ${name}` })
    checkIn = checkOut
  })

  ;(packageItem.activities ?? [])
    .filter((activity) => activity.dayNumber === dayNumber)
    .forEach((activity) => {
      entries.push({
        kind: 'activity',
        title: activity.name ?? 'Activity',
        detail: [activity.city, activity.durationMinutes ? `${activity.durationMinutes} min` : '']
          .filter(Boolean)
          .join(' · ') || undefined,
      })
    })

  return entries
    .map((entry) => ({ ...entry, link }))
    .sort((first, second) => (first.time ?? '99').localeCompare(second.time ?? '99'))
}
