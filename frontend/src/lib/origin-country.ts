import { useCallback, useSyncExternalStore } from 'react'
import type { PackageResponse, PackageStartingOption } from '../api/packages'

/**
 * The country a traveller starts from. Packages begin with a flight, so someone in France should see the packages
 * that fly from France. The choice is kept in this browser; an empty text means "every country".
 */
const KEY = 'travel-platform.origin-country'
const CHANGED = 'travel-platform:origin-country'

export function readOriginCountry(): string {
  try {
    return window.localStorage.getItem(KEY) ?? ''
  } catch {
    return ''
  }
}

export function writeOriginCountry(code: string): void {
  try {
    if (code) window.localStorage.setItem(KEY, code)
    else window.localStorage.removeItem(KEY)
  } catch {
    // a browser without storage simply forgets the choice
  }
  window.dispatchEvent(new Event(CHANGED))
}

function subscribe(callback: () => void): () => void {
  window.addEventListener(CHANGED, callback)
  window.addEventListener('storage', callback)
  return () => {
    window.removeEventListener(CHANGED, callback)
    window.removeEventListener('storage', callback)
  }
}

/** The chosen start country (a two-letter code or '') and a function to change it. Every page that uses it follows. */
export function useOriginCountry(): [string, (code: string) => void] {
  const code = useSyncExternalStore(subscribe, readOriginCountry, () => '')
  const set = useCallback((next: string) => writeOriginCountry(next), [])
  return [code, set]
}

/** "TR" becomes "Türkiye" (or the name the browser knows); an unknown code is shown as it is. */
export function countryName(code: string): string {
  try {
    return new Intl.DisplayNames(['en'], { type: 'region' }).of(code.toUpperCase()) ?? code
  } catch {
    return code
  }
}

/**
 * The countries a trip can start in: those of the airports the site can search, so a traveller from Germany or Spain
 * can pick their own country even before a package starts there.
 */
const START_COUNTRIES = [
  'AE', 'AT', 'BE', 'BG', 'CA', 'CH', 'CZ', 'DE', 'DK', 'EG', 'ES', 'FI', 'FR', 'GB', 'GR', 'HR', 'HU', 'IE', 'IN',
  'IS', 'IT', 'JP', 'KR', 'NL', 'NO', 'PL', 'PT', 'QA', 'RO', 'RS', 'RU', 'SE', 'SG', 'TH', 'TR', 'US',
]

/** Every country to choose from, by name: the ones above and any country a package starts in. */
export function originCountries(packages: PackageResponse[]): Array<{ code: string; name: string }> {
  const codes = new Set<string>(START_COUNTRIES)
  for (const item of packages) {
    if (item.originCountryCode) codes.add(item.originCountryCode.toUpperCase())
    for (const option of item.startingOptions ?? []) {
      if (option.countryCode) codes.add(option.countryCode.toUpperCase())
    }
  }
  return [...codes].map((code) => ({ code, name: countryName(code) })).sort((a, b) => a.name.localeCompare(b.name))
}

export function withAvailableStartingOptions(
  item: PackageResponse,
  options: PackageStartingOption[],
): PackageResponse {
  const cheapest = options.reduce((a, b) => a.pricePerPerson <= b.pricePerPerson ? a : b)
  return {
    ...item, startingOptions: options, pricePerPerson: cheapest.pricePerPerson,
    originalPricePerPerson: cheapest.originalPricePerPerson,
    departures: (item.departures ?? []).filter((departure) =>
      options.some((option) => option.departureDate === departure.departureDate)).map((departure) => {
      const matching = options.filter((option) => option.departureDate === departure.departureDate)
      return { ...departure, capacity: matching.reduce((sum, option) => sum + option.capacity, 0),
        remainingCapacity: matching.every((option) => option.remainingCapacity != null)
          ? matching.reduce((sum, option) => sum + (option.remainingCapacity ?? 0), 0) : null }
    }),
  }
}

/**
 * The packages that start in the chosen country. An empty choice keeps every package.
 */
export function packagesFrom(
  packages: PackageResponse[],
  code: string,
): { items: PackageResponse[]; none: boolean } {
  const wanted = code.toUpperCase()
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Europe/Istanbul', year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(new Date())
  const part = (type: string) => parts.find((value) => value.type === type)?.value
  const today = `${part('year')}-${part('month')}-${part('day')}`
  const items = packages.flatMap((item) => {
    if (item.startingOptions?.length) {
      const options = item.startingOptions.filter(
        (option) => (!wanted || option.countryCode?.toUpperCase() === wanted) && option.departureDate > today,
      )
      if (!options.length) return []
      return [withAvailableStartingOptions(item, options)]
    }
    return !wanted || item.originCountryCode?.toUpperCase() === wanted ? [item] : []
  })
  return { items, none: Boolean(wanted) && items.length === 0 }
}
