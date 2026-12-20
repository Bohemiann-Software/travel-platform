/**
 * Where a package goes, as a city and a country.
 *
 * A package only stores its destination as one text, usually the city. The country comes from this list of
 * cities so the destination box can offer "Istanbul, Türkiye" and "Türkiye" (every city of the country).
 * A destination that is not in the list is still found by its name; it just has no country.
 * The better home for the country is the package itself, once the backend sends it.
 */
const CITIES: Array<[city: string, country: string]> = [
  ['Istanbul', 'Türkiye'], ['Ankara', 'Türkiye'], ['Izmir', 'Türkiye'], ['Antalya', 'Türkiye'], ['Bodrum', 'Türkiye'],
  ['Cappadocia', 'Türkiye'], ['Trabzon', 'Türkiye'], ['Fethiye', 'Türkiye'], ['Marmaris', 'Türkiye'],
  ['Lisbon', 'Portugal'], ['Porto', 'Portugal'], ['Faro', 'Portugal'], ['Madeira', 'Portugal'],
  ['Madrid', 'Spain'], ['Barcelona', 'Spain'], ['Seville', 'Spain'], ['Valencia', 'Spain'], ['Malaga', 'Spain'],
  ['Rome', 'Italy'], ['Milan', 'Italy'], ['Venice', 'Italy'], ['Florence', 'Italy'], ['Naples', 'Italy'],
  ['Paris', 'France'], ['Nice', 'France'], ['Lyon', 'France'], ['Marseille', 'France'],
  ['London', 'United Kingdom'], ['Edinburgh', 'United Kingdom'], ['Manchester', 'United Kingdom'],
  ['Berlin', 'Germany'], ['Munich', 'Germany'], ['Hamburg', 'Germany'], ['Frankfurt', 'Germany'],
  ['Vienna', 'Austria'], ['Salzburg', 'Austria'], ['Innsbruck', 'Austria'],
  ['Prague', 'Czechia'], ['Budapest', 'Hungary'], ['Warsaw', 'Poland'], ['Krakow', 'Poland'],
  ['Amsterdam', 'Netherlands'], ['Brussels', 'Belgium'], ['Zurich', 'Switzerland'], ['Geneva', 'Switzerland'],
  ['Athens', 'Greece'], ['Santorini', 'Greece'], ['Mykonos', 'Greece'], ['Crete', 'Greece'],
  ['Dubrovnik', 'Croatia'], ['Split', 'Croatia'], ['Copenhagen', 'Denmark'], ['Stockholm', 'Sweden'],
  ['Oslo', 'Norway'], ['Tromsø', 'Norway'], ['Bergen', 'Norway'], ['Reykjavik', 'Iceland'], ['Helsinki', 'Finland'],
  ['Cairo', 'Egypt'], ['Hurghada', 'Egypt'], ['Luxor', 'Egypt'], ['Marrakech', 'Morocco'], ['Casablanca', 'Morocco'],
  ['Dubai', 'United Arab Emirates'], ['Abu Dhabi', 'United Arab Emirates'], ['Doha', 'Qatar'],
  ['Tokyo', 'Japan'], ['Kyoto', 'Japan'], ['Osaka', 'Japan'], ['Seoul', 'South Korea'], ['Bangkok', 'Thailand'],
  ['Singapore', 'Singapore'], ['Bali', 'Indonesia'], ['New York', 'United States'], ['Los Angeles', 'United States'],
  ['Miami', 'United States'], ['Toronto', 'Canada'], ['Mexico City', 'Mexico'], ['Cancun', 'Mexico'],
]

/** Other spellings people type for a country or a city. */
const ALIASES: Record<string, string> = { Türkiye: 'Turkey', Czechia: 'Czech Republic' }

/** Lower case, no accents: "Tromsø" and "tromso", "Türkiye" and "turkiye" are the same word. */
export function plain(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/ø/gi, 'o')
    .replace(/ı/g, 'i')
    .toLowerCase()
    .trim()
}

const COUNTRY_BY_CITY = new Map(CITIES.map(([city, country]) => [plain(city), country]))

export function countryOf(destination: string): string | null {
  return COUNTRY_BY_CITY.get(plain(destination)) ?? null
}

/** Does the typed text fit the name of a city or a country? Accents and capitals do not matter. */
export function nameMatches(name: string, query: string, alias = ''): boolean {
  const words = plain(query).split(/[\s,]+/).filter(Boolean)
  const text = plain(`${name} ${alias}`)
  return words.every((word) => text.includes(word))
}

/** Does a package destination fit the chosen country and the typed city? An empty field means "any". */
export function destinationMatches(destination: string, country: string, city: string): boolean {
  if (city.trim() && !nameMatches(destination, city)) return false
  if (country.trim()) {
    const own = countryOf(destination)
    if (!own || !nameMatches(own, country, ALIASES[own] ?? '')) return false
  }
  return true
}

/** The countries of the destinations that fit the typed text, once each. */
export function countryOptions(destinations: string[], query: string): string[] {
  const countries = new Set<string>()
  for (const destination of destinations) {
    const country = countryOf(destination)
    if (country && nameMatches(country, query, ALIASES[country] ?? '')) countries.add(country)
  }
  return [...countries].sort((a, b) => a.localeCompare(b))
}

/** The cities that fit the typed text, only those of the chosen country when there is one. */
export function cityOptions(destinations: string[], country: string, query: string): string[] {
  const cities = new Set<string>()
  for (const raw of destinations) {
    const destination = raw.trim()
    if (destination && destinationMatches(destination, country, query)) cities.add(destination)
  }
  return [...cities].sort((a, b) => a.localeCompare(b))
}
