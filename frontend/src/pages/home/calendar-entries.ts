import type { Booking } from '../../api/bookings'
import type { PackageResponse } from '../../api/packages'
import { bookingTitle } from '../bookings/booking-view'
import { bookingFlights } from '../packages/package-booking-flights'
import type { SavedPackage } from '../plan/saved-packages'
import { dateOf, entriesForDay, timeOf, type DayEntry } from './trip-week'

/** What one thing on the calendar puts on a date. */
export interface CalendarSource {
  id: string
  entriesOn: (date: string) => DayEntry[]
}

/** A paid booking: a package day by day, a stay by its check-in and check-out, a flight by its departures. */
export function bookingSource(booking: Booking, packageItem: PackageResponse | null = null): CalendarSource | null {
  const start = booking.serviceStartDate
  const end = booking.serviceEndDate
  if (booking.itemType === 'PACKAGE') {
    if (!packageItem) return null
    return { id: `booking:${booking.id}`, entriesOn: (date) => entriesForDay(packageItem, start, end, date) }
  }
  if (booking.itemType === 'HOTEL') {
    const name = bookingTitle(booking)
    const detail = booking.snapshotDetails?.roomName || undefined
    const { source, externalId } = booking.snapshotDetails ?? {}
    const link = {
      to: source && externalId ? `/hotels/${encodeURIComponent(source)}/${encodeURIComponent(externalId)}` : `/bookings/${booking.id}`,
      label: 'Hotel details',
    }
    return {
      id: `booking:${booking.id}`,
      entriesOn: (date) => [
        ...(date === start ? [{ kind: 'hotel' as const, title: `Check in · ${name}`, detail, link }] : []),
        ...(date === end ? [{ kind: 'hotel' as const, title: `Check out · ${name}`, detail, link }] : []),
      ],
    }
  }
  const { startingFlight, returnFlight } = bookingFlights(booking.snapshotDetails)
  const legs = [
    { flight: startingFlight, date: dateOf(startingFlight?.departureAt) ?? start },
    { flight: returnFlight, date: dateOf(returnFlight?.departureAt) ?? end },
  ]
  return {
    id: `booking:${booking.id}`,
    entriesOn: (date) =>
      legs.flatMap(({ flight, date: day }) =>
        flight && day === date
          ? [
              {
                kind: 'flight' as const,
                time: timeOf(flight.departureAt),
                title: `Flight ${[flight.origin, flight.destination].filter(Boolean).join(' → ')}`,
                detail: [flight.airline, flight.flightNumber].filter(Boolean).join(' ') || undefined,
                link: { to: `/bookings/${booking.id}`, label: 'Flight details' },
              },
            ]
          : [],
      ),
  }
}

/** A package the traveller kept: its flights, its stay and the things to do the traveller planned. */
export function savedPackageSource(saved: SavedPackage): CalendarSource {
  const slices = saved.plan.flight?.offer.slices ?? []
  const hotel = saved.plan.hotel
  const link = { to: `/my-packages/${saved.id}`, label: 'Package details' }
  return {
    id: `package:${saved.id}`,
    entriesOn: (date) => [
      ...slices
        .filter((slice) => slice.departingAtLocal.slice(0, 10) === date)
        .map((slice) => ({
          kind: 'flight' as const,
          time: timeOf(slice.departingAtLocal),
          title: `Flight ${slice.originCode} → ${slice.destinationCode}`,
          detail: saved.plan.flight?.offer.airlineName || undefined,
          link,
        })),
      ...(hotel && hotel.stay.checkIn === date ? [{ kind: 'hotel' as const, title: `Check in · ${hotel.hotel.name}`, link }] : []),
      ...(hotel && hotel.stay.checkOut === date ? [{ kind: 'hotel' as const, title: `Check out · ${hotel.hotel.name}`, link }] : []),
      ...saved.own.activities
        .filter((activity) => activity.day === date)
        .map((activity) => ({ kind: 'activity' as const, time: activity.time || undefined, title: activity.title, link })),
    ],
  }
}
