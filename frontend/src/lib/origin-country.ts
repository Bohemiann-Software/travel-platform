import { useCallback, useSyncExternalStore } from 'react'
import type { PackageResponse } from '../api/packages'

/**
 * The country a traveller starts from. Packages begin with a flight, so someone in France should see the packages
 * that fly from France first. The choice is kept in this browser; an empty text means "every country".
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
  'IS', 'IT', 'JP', 'KR', 'NL', 'NO', 'PL', 'PT', 'QA', 'RO', 'RS', 'SE', 'SG', 'TH', 'TR', 'US',
]

/** Every country to choose from, by name: the ones above and any country a package starts in. */
export function originCountries(packages: PackageResponse[]): Array<{ code: string; name: string }> {
  const codes = new Set<string>(START_COUNTRIES)
  for (const item of packages) {
    if (item.originCountryCode) codes.add(item.originCountryCode.toUpperCase())
  }
  return [...codes].map((code) => ({ code, name: countryName(code) })).sort((a, b) => a.name.localeCompare(b.name))
}

/**
 * The packages that start in the chosen country. When the choice is empty, every package is kept. When the country has
 * no package yet, every package is kept too and `none` says so, so the page can tell the visitor instead of going bare.
 */
export function packagesFrom(
  packages: PackageResponse[],
  code: string,
): { items: PackageResponse[]; none: boolean } {
  if (!code) return { items: packages, none: false }
  const wanted = code.toUpperCase()
  const items = packages.filter((item) => item.originCountryCode?.toUpperCase() === wanted)
  return items.length > 0 ? { items, none: false } : { items: packages, none: true }
}
