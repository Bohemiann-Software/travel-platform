import type { Booking } from '../../api/bookings'
import { airportPlace, cityPlace } from '../flights/airport-coordinates'

export interface BookedPlace {
  id: string
  name: string
  lat: number
  lon: number
  tone: 'airport' | 'hotel'
  /** What is known about the place, shown under the map. */
  note?: string
}

/** The airport codes of a flight booking, read from its route ("IST → LIS"): where it leaves and where it lands. */
export function routeCodes(route: string | undefined): string[] {
  return (route ?? '').match(/\b[A-Z]{3}\b/g) ?? []
}

/** The airports of a flight booking, with their places; the codes the site does not know are left out. */
export function flightPlaces(booking: Booking): BookedPlace[] {
  const codes = routeCodes(booking.snapshotDetails?.route)
  const unique = codes.filter((code, index) => codes.indexOf(code) === index)
  return unique.flatMap((code, index) => {
    const spot = airportPlace(code)
    return spot
      ? [{
          id: `airport-${code}`,
          name: `${spot.city ?? code} airport (${code})`,
          lat: spot.lat,
          lon: spot.lon,
          tone: 'airport' as const,
          note: index === 0 ? 'Leaves from here' : 'Lands here',
        }]
      : []
  })
}

/**
 * The place of a hotel booking: the position kept with the booking, else the one the hotel offers gave, else the
 * centre of its city (said so, because that is not the hotel).
 */
export function hotelPlace(
  booking: Booking,
  found?: { latitude?: number | null; longitude?: number | null; address?: string | null } | null,
): { place: BookedPlace | null; exact: boolean; address: string | null } {
  const details = booking.snapshotDetails
  const lat = details?.latitude ?? found?.latitude
  const lon = details?.longitude ?? found?.longitude
  const address = details?.address ?? found?.address ?? null
  const name = details?.hotelName ?? 'Your hotel'
  if (typeof lat === 'number' && typeof lon === 'number') {
    return { place: { id: 'hotel', name, lat, lon, tone: 'hotel', note: address ?? undefined }, exact: true, address }
  }
  const centre = details?.city ? cityPlace(details.city) : null
  return {
    place: centre ? { id: 'hotel', name: `${name} (city centre)`, lat: centre.lat, lon: centre.lon, tone: 'hotel' } : null,
    exact: false,
    address,
  }
}

export function googleMapsUrl(place: { lat: number; lon: number }): string {
  return `https://www.google.com/maps/search/?api=1&query=${place.lat},${place.lon}`
}
