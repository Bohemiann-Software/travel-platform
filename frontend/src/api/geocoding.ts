import { countryOfCity } from '../pages/flights/airport-coordinates'

/** Open-Meteo's place search: free for non-commercial use, no key. Only the city name is sent to it. */
const PLACE_SEARCH = 'https://geocoding-api.open-meteo.com/v1/search'
const HOME_COUNTRY = 'TR'
const WAIT_MS = 4000

/**
 * The country code of a city, which the hotel provider insists on. The cities of the flights table answer at once;
 * any other is looked up, and the best known place of that name wins. Türkiye when nothing can be found.
 */
export async function findCountry(city: string): Promise<string> {
  const known = countryOfCity(city)
  if (known) return known
  try {
    const response = await fetch(`${PLACE_SEARCH}?name=${encodeURIComponent(city.trim())}&count=1`, {
      signal: AbortSignal.timeout(WAIT_MS),
    })
    const body = (await response.json()) as { results?: { country_code?: string }[] }
    return body.results?.[0]?.country_code ?? HOME_COUNTRY
  } catch {
    return HOME_COUNTRY
  }
}

export interface Place {
  key: string
  name: string
  region?: string
  country: string
  countryCode: string
}

/** Towns whose name starts like the text, for the city box. An empty list when the service cannot be reached. */
export async function searchCities(text: string): Promise<Place[]> {
  try {
    const response = await fetch(`${PLACE_SEARCH}?name=${encodeURIComponent(text)}&count=10&language=en`, {
      signal: AbortSignal.timeout(WAIT_MS),
    })
    const body = (await response.json()) as {
      results?: { name: string; admin1?: string; country?: string; country_code?: string; feature_code?: string }[]
    }
    const places = (body.results ?? [])
      // PPL* are populated places; the service also knows dams, mountains and airports
      .filter((r) => r.feature_code?.startsWith('PPL') && r.country_code)
      .map((r) => ({
        key: `${r.name}|${r.admin1 ?? ''}|${r.country_code}`,
        name: r.name,
        region: r.admin1,
        country: r.country ?? r.country_code!,
        countryCode: r.country_code!,
      }))
    return [...new Map(places.map((place) => [place.key, place])).values()].slice(0, 6)
  } catch {
    return []
  }
}
