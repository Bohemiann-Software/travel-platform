import type { LatLon, TravelMode } from './geo'

/** A road route between two places: the distance and time the router gives, and the line to draw. */
export interface RoadRoute {
  distanceKm: number
  minutes: number
  path: LatLon[]
}

/**
 * Walking and driving routes come from the public OSRM servers of the OpenStreetMap community (no key). They are
 * meant for light use, which a route asked for by a click is; before launch the call should move behind our own
 * backend, which can add a key and a limit. Public transport has no free router, so it is not asked here: the
 * page links to the directions in Google Maps instead.
 */
const SERVERS: Record<Exclude<TravelMode, 'transit'>, string> = {
  walking: 'https://routing.openstreetmap.de/routed-foot/route/v1/driving',
  driving: 'https://routing.openstreetmap.de/routed-car/route/v1/driving',
}

const cache = new Map<string, Promise<RoadRoute>>()

export function fetchRoute(from: LatLon, to: LatLon, mode: Exclude<TravelMode, 'transit'>): Promise<RoadRoute> {
  const coordinates = `${from.lon},${from.lat};${to.lon},${to.lat}`
  const key = `${mode}:${coordinates}`
  const cached = cache.get(key)
  if (cached) return cached

  const request = fetch(`${SERVERS[mode]}/${coordinates}?overview=full&geometries=geojson`)
    .then((response) => {
      if (!response.ok) throw new Error(`The route service answered ${response.status}.`)
      return response.json() as Promise<{
        code: string
        routes?: { distance: number; duration: number; geometry: { coordinates: [number, number][] } }[]
      }>
    })
    .then((body) => {
      const route = body.routes?.[0]
      if (body.code !== 'Ok' || !route) throw new Error('No road route was found between these two places.')
      return {
        distanceKm: route.distance / 1000,
        minutes: Math.max(1, Math.round(route.duration / 60)),
        path: route.geometry.coordinates.map(([lon, lat]) => ({ lat, lon })),
      }
    })
  cache.set(key, request)
  // a failed request must not stay in the cache, or the retry would get the same failure
  request.catch(() => cache.delete(key))
  return request
}
