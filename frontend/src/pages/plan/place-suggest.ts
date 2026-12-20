import { AIRPORT_PLACES, airportOfCity, countryOfCity } from '../flights/airport-coordinates'

export interface PlaceSuggestion {
  city: string
  countryCode: string
  country: string
  /** IATA code of the airport that serves it. */
  code: string
}

const names = new Intl.DisplayNames(['en'], { type: 'region' })

function fold(text: string): string {
  return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim()
}

function allPlaces(): PlaceSuggestion[] {
  const seen = new Set<string>()
  const places: PlaceSuggestion[] = []
  for (const place of Object.values(AIRPORT_PLACES)) {
    if (seen.has(place.city)) continue
    seen.add(place.city)
    const countryCode = countryOfCity(place.city)
    const airport = airportOfCity(place.city)
    if (!countryCode || !airport) continue
    places.push({ city: place.city, countryCode, country: names.of(countryCode) ?? countryCode, code: airport.code })
  }
  return places.sort((a, b) => a.city.localeCompare(b.city))
}

/**
 * The places that go with what is typed: a city (or its country, or the country code) that starts with it first,
 * then the ones that have it inside. "t" finds Turkey and Trabzon, "i" finds Iceland, India and Istanbul.
 */
export function suggestPlaces(text: string, limit = 8): PlaceSuggestion[] {
  const wanted = fold(text)
  if (!wanted) return []
  const starts: PlaceSuggestion[] = []
  const inside: PlaceSuggestion[] = []
  for (const place of allPlaces()) {
    const city = fold(place.city)
    const country = fold(place.country)
    if (city.startsWith(wanted) || country.startsWith(wanted) || fold(place.countryCode) === wanted) starts.push(place)
    else if (city.includes(wanted) || country.includes(wanted)) inside.push(place)
  }
  return [...starts, ...inside].slice(0, limit)
}
