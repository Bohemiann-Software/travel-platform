import type { PackageItineraryEntry } from '../../api/packages'

/** A hotel or an activity of a package, with its number in the order the admin chose. */
export interface PackageStop {
  id: string
  /** Counts every hotel and activity in order, so the number in the list and on the map are the same. */
  number: number
  name: string
  /** "HH:mm" when the admin gave a time; the order does not depend on it. */
  time: string | null
  place: { lat: number; lon: number } | null
}

function placeOf(latitude?: number | null, longitude?: number | null) {
  return typeof latitude === 'number' && typeof longitude === 'number'
    ? { lat: latitude, lon: longitude }
    : null
}

export function packageStops(itinerary: PackageItineraryEntry[]): PackageStop[] {
  let number = 0
  const stops: PackageStop[] = []
  for (const entry of itinerary) {
    if (entry.kind === 'flight') continue
    number += 1
    if (entry.kind === 'hotel') {
      stops.push({
        id: `hotel-${entry.hotel.hotelId}`,
        number,
        name: entry.hotel.name?.trim() || `Hotel #${entry.hotel.hotelId}`,
        time: entry.hotel.startTime?.slice(0, 5) ?? null,
        place: placeOf(entry.hotel.latitude, entry.hotel.longitude),
      })
    } else {
      stops.push({
        id: `activity-${entry.activity.activityId}`,
        number,
        name: entry.activity.name?.trim() || `Activity #${entry.activity.activityId}`,
        time: entry.activity.startTime?.slice(0, 5) ?? null,
        place: placeOf(entry.activity.latitude, entry.activity.longitude),
      })
    }
  }
  return stops
}
