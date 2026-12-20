/** Distances and routes on the globe, used by the maps. */

const EARTH_RADIUS_KM = 6371
const rad = (degrees: number) => (degrees * Math.PI) / 180
const deg = (radians: number) => (radians * 180) / Math.PI

export interface LatLon {
  lat: number
  lon: number
}

/** Straight-line (great-circle) distance in kilometres. */
export function distanceKm(from: LatLon, to: LatLon): number {
  const dLat = rad(to.lat - from.lat)
  const dLon = rad(to.lon - from.lon)
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(rad(from.lat)) * Math.cos(rad(to.lat)) * Math.sin(dLon / 2) ** 2
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(a)))
}

/** Points along the shortest path between two places, so a flight is drawn as the arc it flies. */
export function greatCircle(from: LatLon, to: LatLon, steps = 48): LatLon[] {
  const lat1 = rad(from.lat)
  const lon1 = rad(from.lon)
  const lat2 = rad(to.lat)
  const lon2 = rad(to.lon)
  const delta = distanceKm(from, to) / EARTH_RADIUS_KM
  if (delta === 0) return [from, to]
  const points: LatLon[] = []
  for (let step = 0; step <= steps; step += 1) {
    const f = step / steps
    const a = Math.sin((1 - f) * delta) / Math.sin(delta)
    const b = Math.sin(f * delta) / Math.sin(delta)
    const x = a * Math.cos(lat1) * Math.cos(lon1) + b * Math.cos(lat2) * Math.cos(lon2)
    const y = a * Math.cos(lat1) * Math.sin(lon1) + b * Math.cos(lat2) * Math.sin(lon2)
    const z = a * Math.sin(lat1) + b * Math.sin(lat2)
    points.push({ lat: deg(Math.atan2(z, Math.sqrt(x * x + y * y))), lon: deg(Math.atan2(y, x)) })
  }
  return points
}

export type TravelMode = 'walking' | 'driving' | 'transit'

export const TRAVEL_MODE_LABELS: Record<TravelMode, string> = {
  walking: 'Walk',
  driving: 'Drive',
  transit: 'Public transport',
}

/** A straight line is shorter than any road, so the estimate scales it up by a typical detour. */
const DETOUR = 1.3
const SPEED_KMH: Record<TravelMode, number> = { walking: 5, driving: 35, transit: 22 }

/** Minutes for a straight-line distance; only an estimate, and labelled as one where it is shown. */
export function estimateMinutes(km: number, mode: TravelMode): number {
  return Math.max(1, Math.round(((km * DETOUR) / SPEED_KMH[mode]) * 60))
}

export function formatMinutes(minutes: number): string {
  if (minutes < 60) return `${minutes} min`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest === 0 ? `${hours} h` : `${hours} h ${rest} min`
}

export function formatKm(km: number): string {
  return km < 1 ? `${Math.round(km * 10) * 100} m`.replace(/^0 m$/, '100 m') : `${km.toFixed(km < 10 ? 1 : 0)} km`
}

/** Opens the directions in Google Maps, where public transport is available without any key of ours. */
export function directionsUrl(from: LatLon, to: LatLon, mode: TravelMode): string {
  const params = new URLSearchParams({
    api: '1',
    origin: `${from.lat},${from.lon}`,
    destination: `${to.lat},${to.lon}`,
    travelmode: mode,
  })
  return `https://www.google.com/maps/dir/?${params.toString()}`
}
