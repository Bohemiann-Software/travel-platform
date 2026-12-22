/**
 * The hotel search lives in the URL.
 *
 * Reason: a search is something people share, bookmark and reach again with the
 * back button, and the detail page has to be able to ask for the same stay the
 * results were priced for. So the query string is the single source of truth and
 * these two functions are the only place that knows its shape.
 */
import type { BoardType, HotelSearchQuery, HotelSortOption, HotelSummary } from '../../api/hotels'
import { AMENITY_CODES } from '../../api/types'
import { countryOfCity } from '../flights/airport-coordinates'

export const DEFAULT_CURRENCY = 'EUR'
export const DEFAULT_PAGE_SIZE = 10

/** ISO date (yyyy-MM-dd) of today plus the given number of days. */
export function isoDate(daysFromToday: number, today: Date = new Date()): string {
  const date = new Date(today.getTime())
  date.setDate(date.getDate() + daysFromToday)
  return date.toISOString().slice(0, 10)
}

/**
 * A stay three weeks out, two nights long. Dates in the past return no
 * availability from the provider, so a sensible default keeps the first visit
 * (and the demo) from looking broken.
 */
export function defaultStay(today: Date = new Date()): { checkIn: string; checkOut: string } {
  return { checkIn: isoDate(21, today), checkOut: isoDate(23, today) }
}

function toNumber(value: string | null): number | undefined {
  if (value === null || value.trim() === '') return undefined
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : undefined
}

function toPositiveInt(value: string | null, fallback: number): number {
  const parsed = toNumber(value)
  return parsed !== undefined && parsed >= 1 ? Math.floor(parsed) : fallback
}

const BOARD_TYPES: BoardType[] = [
  'ROOM_ONLY',
  'BREAKFAST',
  'HALF_BOARD',
  'FULL_BOARD',
  'ALL_INCLUSIVE',
]

const SORT_VALUES: HotelSortOption[] = [
  'PRICE_ASC',
  'PRICE_DESC',
  'RATING_DESC',
  'STARS_DESC',
  'NAME_ASC',
]

/** Reads a complete, valid search out of the query string, filling the gaps. */
export function parseSearchParams(
  params: URLSearchParams,
  today: Date = new Date(),
): HotelSearchQuery {
  const stay = defaultStay(today)
  const boardType = params.get('boardType') as BoardType | null
  const sort = params.get('sort') as HotelSortOption | null
  const city = params.get('city')?.trim() ?? ''
  const explicitCountry = params.get('countryCode')?.trim().toUpperCase()
  const countryCode = explicitCountry || (city ? (countryOfCity(city) ?? undefined) : undefined)

  return {
    city,
    countryCode,
    checkIn: params.get('checkIn') || stay.checkIn,
    checkOut: params.get('checkOut') || stay.checkOut,
    adults: toPositiveInt(params.get('adults'), 2),
    rooms: toPositiveInt(params.get('rooms'), 1),
    currency: params.get('currency')?.trim().toUpperCase() || DEFAULT_CURRENCY,
    minPrice: toNumber(params.get('minPrice')),
    maxPrice: toNumber(params.get('maxPrice')),
    minRating: toNumber(params.get('minRating')),
    stars: params
      .getAll('stars')
      .map((value) => Number(value))
      .filter((value) => value >= 1 && value <= 5),
    amenities: params.getAll('amenities').filter((code) => AMENITY_CODES.includes(code as never)),
    boardType: boardType && BOARD_TYPES.includes(boardType) ? boardType : undefined,
    sort: sort && SORT_VALUES.includes(sort) ? sort : 'PRICE_ASC',
    page: Math.max(0, toNumber(params.get('page')) ?? 0),
    size: toPositiveInt(params.get('size'), DEFAULT_PAGE_SIZE),
  }
}

/** Writes a search back into a query string, leaving out everything empty. */
export function toSearchParams(query: HotelSearchQuery): URLSearchParams {
  const params = new URLSearchParams()
  const put = (key: string, value: string | number | undefined | null) => {
    if (value === undefined || value === null || value === '') return
    params.set(key, String(value))
  }

  put('city', query.city)
  put('countryCode', query.countryCode)
  put('checkIn', query.checkIn)
  put('checkOut', query.checkOut)
  put('adults', query.adults)
  put('rooms', query.rooms)
  put('currency', query.currency)
  put('minPrice', query.minPrice)
  put('maxPrice', query.maxPrice)
  put('minRating', query.minRating)
  ;(query.stars ?? []).forEach((value) => params.append('stars', String(value)))
  ;(query.amenities ?? []).forEach((code) => params.append('amenities', String(code)))
  put('boardType', query.boardType)
  put('sort', query.sort)
  if ((query.page ?? 0) > 0) put('page', query.page)
  if ((query.size ?? DEFAULT_PAGE_SIZE) !== DEFAULT_PAGE_SIZE) put('size', query.size)

  return params
}

/** True when the search can be sent: the provider needs a city and a valid stay. */
export function isSearchable(query: HotelSearchQuery): boolean {
  return (
    query.city.trim().length > 0 &&
    Boolean(query.checkIn) &&
    Boolean(query.checkOut) &&
    query.checkOut > query.checkIn
  )
}

/** Nights between the two dates, at least one. */
export function nightsBetween(checkIn: string, checkOut: string): number {
  const from = Date.parse(checkIn)
  const to = Date.parse(checkOut)
  if (Number.isNaN(from) || Number.isNaN(to)) return 1
  return Math.max(1, Math.round((to - from) / 86_400_000))
}

/**
 * Link to a hotel's detail page, carrying the stay the results were priced for.
 * A provider hotel is addressed by source plus the provider's own id, because
 * our numeric id only exists once the hotel has been stored locally.
 */
export function detailHref(hotel: HotelSummary, query: HotelSearchQuery): string {
  const params = new URLSearchParams({
    checkIn: query.checkIn,
    checkOut: query.checkOut,
    adults: String(query.adults),
    rooms: String(query.rooms),
  })
  if (query.currency) params.set('currency', query.currency)
  return `/hotels/${encodeURIComponent(hotel.source)}/${encodeURIComponent(
    hotel.externalId,
  )}?${params.toString()}`
}

/** "Sun 16 - Wed 19 Mar 2027 - 3 nights - 1 adult", as the stay bar shows it. */
export function stayLabel(query: HotelSearchQuery, nights: number): string {
  const format = (iso: string) => {
    const date = new Date(iso)
    return Number.isNaN(date.getTime())
      ? iso
      : date.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' })
  }
  const guests = `${query.adults} adult${query.adults === 1 ? '' : 's'}`
  const rooms = query.rooms > 1 ? ` · ${query.rooms} rooms` : ''
  return `${format(query.checkIn)} – ${format(query.checkOut)} · ${nights} night${
    nights === 1 ? '' : 's'
  } · ${guests}${rooms}`
}

/**
 * Link to the side-by-side comparison. The chosen stays travel in the URL as
 * `source:externalId` pairs together with the stay, so the comparison is
 * shareable and survives a reload, exactly like the result page.
 */
export function compareHref(hotels: HotelSummary[], query: HotelSearchQuery): string {
  const params = new URLSearchParams({
    ids: hotels.map((hotel) => `${hotel.source}:${hotel.externalId}`).join(','),
    checkIn: query.checkIn,
    checkOut: query.checkOut,
    adults: String(query.adults),
    rooms: String(query.rooms),
  })
  if (query.currency) params.set('currency', query.currency)
  if (query.city) params.set('city', query.city)
  return `/hotels/compare?${params.toString()}`
}

/** Reads the `ids` parameter of the comparison page back into provider pairs. */
export function parseCompareIds(params: URLSearchParams): { source: string; externalId: string }[] {
  return (params.get('ids') ?? '')
    .split(',')
    .map((pair) => pair.trim())
    .filter(Boolean)
    .map((pair) => {
      const [source, ...rest] = pair.split(':')
      return { source, externalId: rest.join(':') }
    })
    .filter((pair) => pair.source && pair.externalId)
}
