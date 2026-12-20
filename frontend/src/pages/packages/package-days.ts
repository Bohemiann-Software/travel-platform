import type { PackageActivity, PackageFlight, PackageHotel, PackageResponse } from '../../api/packages'
import { airportPlace } from '../flights/airport-coordinates'

export type DayEventKind = 'flight' | 'checkin' | 'checkout' | 'activity' | 'leave' | 'return'

export interface DayEvent {
  id: string
  kind: DayEventKind
  /** HH:mm, when the admin or the flight gives one. */
  time: string | null
  title: string
  text: string | null
  photos: string[]
  hotel?: PackageHotel
  flight?: PackageFlight
  activity?: PackageActivity
  lat?: number
  lon?: number
}

export interface PackageDayView {
  day: number
  title: string | null
  body: string | null
  events: DayEvent[]
}

function minutes(time: string | null, fallback: number): number {
  const match = time ? /^(\d{1,2}):(\d{2})/.exec(time) : null
  return match ? Number(match[1]) * 60 + Number(match[2]) : fallback
}

function clock(local: string | null | undefined): string | null {
  const match = local ? /T(\d{2}:\d{2})/.exec(local) : null
  return match ? match[1] : null
}

/** The day each stay begins: they follow each other, in the order the admin set. */
export function hotelDays(pkg: PackageResponse): { hotel: PackageHotel; checkIn: number; checkOut: number }[] {
  let day = 1
  return [...(pkg.hotels ?? [])]
    .sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0))
    .map((hotel) => {
      const stay = { hotel, checkIn: day, checkOut: day + hotel.nights }
      day += hotel.nights
      return stay
    })
}

/**
 * The days of a package as the traveller reads them: what the admin wrote for the day, then what happens, in the
 * order of the day. The check-out of a stay comes before the check-in of the next one; a thing with a time goes at
 * that time; the rest keep the order the admin gave them.
 */
export function packageDays(pkg: PackageResponse): PackageDayView[] {
  const count = Math.max(1, pkg.durationDays)
  const flights = [...(pkg.flights ?? [])].sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0))
  const stays = hotelDays(pkg)
  const activities = [...(pkg.activities ?? [])].sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0))
  const notes = new Map((pkg.days ?? []).map((note) => [note.dayNumber, note]))

  return Array.from({ length: count }, (_, index) => {
    const day = index + 1
    const keyed: { at: number; event: DayEvent }[] = []

    flights.forEach((flight, at) => {
      const arrivesToday = at === 0 && day === 1
      const returnsToday = at > 0 && day === count && at === flights.length - 1
      if (!arrivesToday && !returnsToday) return
      const code = arrivesToday ? flight.destination : flight.origin
      const spot = code ? airportPlace(code.trim().toUpperCase()) : null
      const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
      const time = clock(flight.departureAt)
      keyed.push({
        // the flight in is the first thing of the first day, the flight home the last thing of the last one
        at: arrivesToday ? -1000 : 100000,
        event: {
          id: `flight-${at}`,
          kind: 'flight',
          time,
          title: `Flight ${route}`.trim(),
          text: [flight.airline, flight.flightNumber].filter(Boolean).join(' · ') || null,
          photos: [],
          flight,
          lat: spot?.lat,
          lon: spot?.lon,
        },
      })
    })

    stays.forEach(({ hotel, checkIn, checkOut }) => {
      const name = hotel.name?.trim() || `Hotel #${hotel.hotelId}`
      const photos = hotel.photoUrls?.length ? hotel.photoUrls : hotel.mainPhotoUrl ? [hotel.mainPhotoUrl] : []
      if (checkOut === day && day <= count) {
        keyed.push({
          at: 0,
          event: { id: `out-${hotel.hotelId}`, kind: 'checkout', time: null, title: `Check-out · ${name}`, text: null, photos: [], hotel, lat: hotel.latitude ?? undefined, lon: hotel.longitude ?? undefined },
        })
      }
      if (checkIn === day) {
        keyed.push({
          at: minutes(hotel.startTime ?? null, 840),
          event: {
            id: `in-${hotel.hotelId}`,
            kind: 'checkin',
            time: hotel.startTime ?? null,
            title: `Hotel check-in · ${name}`,
            text: hotel.description?.trim() || null,
            photos,
            hotel,
            lat: hotel.latitude ?? undefined,
            lon: hotel.longitude ?? undefined,
          },
        })
      }
    })

    // on the days the traveller sleeps in a stay: from the hotel to the day's plans, and back to the hotel at night
    const todays = activities.filter((activity) => activity.dayNumber === day)
    const sleeping = stays.find(({ checkIn, checkOut }) => checkIn <= day && day < checkOut)
    if (sleeping && todays.length > 0) {
      const { hotel, checkIn } = sleeping
      const name = hotel.name?.trim() || `Hotel #${hotel.hotelId}`
      if (day > checkIn) {
        keyed.push({
          at: 1,
          event: { id: `leave-${hotel.hotelId}`, kind: 'leave', time: null, title: `Leave the hotel · ${name}`, text: null, photos: [], hotel, lat: hotel.latitude ?? undefined, lon: hotel.longitude ?? undefined },
        })
      }
      keyed.push({
        at: 50000,
        event: { id: `return-${hotel.hotelId}`, kind: 'return', time: null, title: `Back to the hotel · ${name}`, text: null, photos: [], hotel, lat: hotel.latitude ?? undefined, lon: hotel.longitude ?? undefined },
      })
    }

    activities
      .filter((activity) => activity.dayNumber === day)
      .forEach((activity, at) => {
        keyed.push({
          at: minutes(activity.startTime ?? null, 900 + at),
          event: {
            id: `activity-${activity.activityId}`,
            kind: 'activity',
            time: activity.startTime ?? null,
            title: activity.name?.trim() || `Activity #${activity.activityId}`,
            text: activity.description?.trim() || null,
            photos: activity.photoUrls ?? [],
            activity,
            lat: activity.latitude ?? undefined,
            lon: activity.longitude ?? undefined,
          },
        })
      })

    keyed.sort((a, b) => a.at - b.at)
    const note = notes.get(day)
    return {
      day,
      title: note?.title?.trim() || null,
      body: note?.body?.trim() || null,
      events: keyed.map((entry) => entry.event),
    }
  })
}
