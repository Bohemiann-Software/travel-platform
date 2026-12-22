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
  ['Cappadocia', 'Türkiye'], ['Trabzon', 'Türkiye'], ['Fethiye', 'Türkiye'], ['Marmaris', 'Türkiye'], ['Dalaman', 'Türkiye'],
  ['Lisbon', 'Portugal'], ['Porto', 'Portugal'], ['Faro', 'Portugal'], ['Madeira', 'Portugal'],
  ['Madrid', 'Spain'], ['Barcelona', 'Spain'], ['Seville', 'Spain'], ['Valencia', 'Spain'], ['Malaga', 'Spain'],
  ['Rome', 'Italy'], ['Milan', 'Italy'], ['Venice', 'Italy'], ['Florence', 'Italy'], ['Naples', 'Italy'],
  ['Paris', 'France'], ['Nice', 'France'], ['Lyon', 'France'], ['Marseille', 'France'],
  ['London', 'United Kingdom'], ['Edinburgh', 'United Kingdom'], ['Manchester', 'United Kingdom'],
  ['Dublin', 'Ireland'], ['Cork', 'Ireland'],
  ['Berlin', 'Germany'], ['Munich', 'Germany'], ['Hamburg', 'Germany'], ['Frankfurt', 'Germany'], ['Düsseldorf', 'Germany'],
  ['Vienna', 'Austria'], ['Salzburg', 'Austria'], ['Innsbruck', 'Austria'],
  ['Prague', 'Czechia'], ['Budapest', 'Hungary'], ['Warsaw', 'Poland'], ['Krakow', 'Poland'],
  ['Amsterdam', 'Netherlands'], ['Brussels', 'Belgium'], ['Zurich', 'Switzerland'], ['Geneva', 'Switzerland'],
  ['Athens', 'Greece'], ['Santorini', 'Greece'], ['Mykonos', 'Greece'], ['Crete', 'Greece'], ['Thessaloniki', 'Greece'],
  ['Dubrovnik', 'Croatia'], ['Split', 'Croatia'], ['Zagreb', 'Croatia'],
  ['Belgrade', 'Serbia'], ['Sofia', 'Bulgaria'], ['Bucharest', 'Romania'], ['Ljubljana', 'Slovenia'],
  ['Copenhagen', 'Denmark'], ['Stockholm', 'Sweden'],
  ['Oslo', 'Norway'], ['Tromsø', 'Norway'], ['Bergen', 'Norway'], ['Reykjavik', 'Iceland'], ['Helsinki', 'Finland'],
  ['Moscow', 'Russia'], ['Saint Petersburg', 'Russia'], ['St. Petersburg', 'Russia'], ['Sochi', 'Russia'], ['Kazan', 'Russia'],
  ['Cairo', 'Egypt'], ['Hurghada', 'Egypt'], ['Luxor', 'Egypt'], ['Marrakech', 'Morocco'], ['Casablanca', 'Morocco'],
  ['Cape Town', 'South Africa'], ['Johannesburg', 'South Africa'], ['Durban', 'South Africa'], ['Pretoria', 'South Africa'],
  ['Nairobi', 'Kenya'], ['Zanzibar', 'Tanzania'],
  ['Dubai', 'United Arab Emirates'], ['Abu Dhabi', 'United Arab Emirates'], ['Doha', 'Qatar'],
  ['New Delhi', 'India'], ['Delhi', 'India'], ['Mumbai', 'India'], ['Goa', 'India'],
  ['Tokyo', 'Japan'], ['Kyoto', 'Japan'], ['Osaka', 'Japan'], ['Seoul', 'South Korea'], ['Bangkok', 'Thailand'],
  ['Phuket', 'Thailand'], ['Singapore', 'Singapore'], ['Bali', 'Indonesia'], ['Hanoi', 'Vietnam'], ['Kuala Lumpur', 'Malaysia'],
  ['Sydney', 'Australia'], ['Melbourne', 'Australia'], ['Auckland', 'New Zealand'],
  ['New York', 'United States'], ['New York City', 'United States'], ['Los Angeles', 'United States'],
  ['Miami', 'United States'], ['Denver', 'United States'], ['Chicago', 'United States'],
  ['San Francisco', 'United States'], ['Boston', 'United States'], ['Seattle', 'United States'],
  ['Las Vegas', 'United States'], ['Washington', 'United States'], ['Washington, D.C.', 'United States'],
  ['Orlando', 'United States'], ['Austin', 'United States'], ['San Diego', 'United States'], ['Honolulu', 'United States'],
  ['Detroit', 'United States'], ['Atlanta', 'United States'], ['Dallas', 'United States'], ['Houston', 'United States'],
  ['Toronto', 'Canada'], ['Vancouver', 'Canada'], ['Montreal', 'Canada'],
  ['Mexico City', 'Mexico'], ['Cancun', 'Mexico'],
  ['Rio de Janeiro', 'Brazil'], ['São Paulo', 'Brazil'], ['Buenos Aires', 'Argentina'], ['Lima', 'Peru'], ['Santiago', 'Chile'],
]

/** Other spellings people type for a country or a city. */
const ALIASES: Record<string, string> = {
  Türkiye: 'Turkey',
  Czechia: 'Czech Republic',
  'United States': 'US USA America',
  'United Kingdom': 'UK Britain England',
  'United Arab Emirates': 'UAE',
  Russia: 'Russian Federation RU',
  'South Africa': 'ZA',
}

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
const KNOWN_COUNTRIES = new Map<string, string>(
  CITIES.flatMap(([, country]) => {
    const entries: Array<[string, string]> = [[plain(country), country]]
    const alias = ALIASES[country]
    if (alias) {
      for (const word of alias.split(/\s+/)) {
        if (word) entries.push([plain(word), country])
      }
    }
    return entries
  }),
)

export function countryOf(destination: string): string | null {
  const normalized = plain(destination)
  const direct = COUNTRY_BY_CITY.get(normalized) ?? KNOWN_COUNTRIES.get(normalized)
  if (direct) return direct
  // handle destinations written as "City, Country"
  if (destination.includes(',')) {
    const parts = destination.split(',').map((part) => plain(part)).filter(Boolean)
    for (const part of parts) {
      const found = COUNTRY_BY_CITY.get(part) ?? KNOWN_COUNTRIES.get(part)
      if (found) return found
    }
  }
  return null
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
