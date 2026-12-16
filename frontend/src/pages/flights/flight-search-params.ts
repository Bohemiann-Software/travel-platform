/**
 * The flight search lives in the URL, exactly like the hotel search: a result
 * page can be shared, the back button works, and the detail page asks for the
 * offer with the same passengers the price was calculated for.
 */
import {
  CABIN_LABELS,
  type CabinClass,
  type DepartureTime,
  type FlightOffer,
  type FlightSearchQuery,
  type FlightSortOption,
  type PassengerCounts,
} from '../../api/flights'
import { passengerLabel } from './flight-format'

export const DEFAULT_PAGE_SIZE = 10
export const MAX_SEATS = 9

const SORT_VALUES: FlightSortOption[] = ['PRICE_ASC', 'DURATION_ASC', 'DEPARTURE_ASC', 'BEST_VALUE']
const CABIN_VALUES = Object.keys(CABIN_LABELS) as CabinClass[]
const TIME_VALUES: DepartureTime[] = ['NIGHT', 'MORNING', 'AFTERNOON', 'EVENING']

export function isoDate(daysFromToday: number, today: Date = new Date()): string {
  const date = new Date(today.getTime())
  date.setDate(date.getDate() + daysFromToday)
  return date.toISOString().slice(0, 10)
}

/** Dates in the past return nothing, so the form starts four weeks out. */
export function defaultDeparture(today: Date = new Date()): string {
  return isoDate(28, today)
}

function toNumber(value: string | null): number | undefined {
  if (value === null || value.trim() === '') return undefined
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : undefined
}

function toInt(value: string | null, fallback: number, min: number, max: number): number {
  const parsed = toNumber(value)
  if (parsed === undefined) return fallback
  return Math.min(max, Math.max(min, Math.floor(parsed)))
}

function toCode(value: string | null): string {
  return (value ?? '').trim().toUpperCase().slice(0, 3)
}

export function parseSearchParams(params: URLSearchParams, today: Date = new Date()): FlightSearchQuery {
  const cabin = params.get('cabinClass') as CabinClass | null
  const sort = params.get('sort') as FlightSortOption | null
  const adults = toInt(params.get('adults'), 1, 1, MAX_SEATS)
  const children = toInt(params.get('children'), 0, 0, MAX_SEATS - 1)

  return {
    origin: toCode(params.get('origin')),
    destination: toCode(params.get('destination')),
    departureDate: params.get('departureDate') || defaultDeparture(today),
    returnDate: params.get('returnDate') || undefined,
    adults,
    children,
    infants: toInt(params.get('infants'), 0, 0, adults),
    cabinClass: cabin && CABIN_VALUES.includes(cabin) ? cabin : 'ECONOMY',
    maxStops: toNumber(params.get('maxStops')),
    airlines: params.getAll('airlines').map((code) => code.toUpperCase()),
    minPrice: toNumber(params.get('minPrice')),
    maxPrice: toNumber(params.get('maxPrice')),
    departureTimes: params
      .getAll('departureTimes')
      .filter((value): value is DepartureTime => TIME_VALUES.includes(value as DepartureTime)),
    checkedBagIncluded: params.get('checkedBagIncluded') === 'true' ? true : undefined,
    sort: sort && SORT_VALUES.includes(sort) ? sort : 'PRICE_ASC',
    page: Math.max(0, toNumber(params.get('page')) ?? 0),
    size: toInt(params.get('size'), DEFAULT_PAGE_SIZE, 1, 50),
  }
}

export function toSearchParams(query: FlightSearchQuery): URLSearchParams {
  const params = new URLSearchParams()
  const put = (key: string, value: string | number | boolean | undefined | null) => {
    if (value === undefined || value === null || value === '') return
    params.set(key, String(value))
  }

  put('origin', query.origin)
  put('destination', query.destination)
  put('departureDate', query.departureDate)
  put('returnDate', query.returnDate)
  put('adults', query.adults)
  if (query.children > 0) put('children', query.children)
  if (query.infants > 0) put('infants', query.infants)
  if (query.cabinClass !== 'ECONOMY') put('cabinClass', query.cabinClass)
  put('maxStops', query.maxStops)
  query.airlines.forEach((code) => params.append('airlines', code))
  put('minPrice', query.minPrice)
  put('maxPrice', query.maxPrice)
  query.departureTimes.forEach((value) => params.append('departureTimes', value))
  if (query.checkedBagIncluded) put('checkedBagIncluded', true)
  if (query.sort !== 'PRICE_ASC') put('sort', query.sort)
  if (query.page > 0) put('page', query.page)
  if (query.size !== DEFAULT_PAGE_SIZE) put('size', query.size)

  return params
}

/** The provider needs two different airport codes and a date. */
export function isSearchable(query: FlightSearchQuery): boolean {
  return (
    /^[A-Z]{3}$/.test(query.origin) &&
    /^[A-Z]{3}$/.test(query.destination) &&
    query.origin !== query.destination &&
    Boolean(query.departureDate) &&
    (!query.returnDate || query.returnDate >= query.departureDate) &&
    query.adults + query.children <= MAX_SEATS &&
    query.infants <= query.adults
  )
}

function passengerParams(query: FlightSearchQuery): URLSearchParams {
  const params = new URLSearchParams({
    adults: String(query.adults),
    children: String(query.children),
    infants: String(query.infants),
  })
  params.set('origin', query.origin)
  params.set('destination', query.destination)
  params.set('departureDate', query.departureDate)
  if (query.returnDate) params.set('returnDate', query.returnDate)
  if (query.cabinClass !== 'ECONOMY') params.set('cabinClass', query.cabinClass)
  return params
}

export function detailHref(offer: FlightOffer, query: FlightSearchQuery): string {
  return `/flights/${encodeURIComponent(offer.offerId)}?${passengerParams(query).toString()}`
}

export function compareHref(offers: FlightOffer[], query: FlightSearchQuery): string {
  const params = passengerParams(query)
  params.set('ids', offers.map((offer) => offer.offerId).join(','))
  return `/flights/compare?${params.toString()}`
}

export function parseCompareIds(params: URLSearchParams): string[] {
  return (params.get('ids') ?? '')
    .split(',')
    .map((id) => id.trim())
    .filter(Boolean)
}

/** Back link from detail/compare to the result list with the same search. */
export function backToResultsHref(params: URLSearchParams): string {
  const keep = new URLSearchParams()
  for (const key of ['origin', 'destination', 'departureDate', 'returnDate', 'adults', 'children', 'infants', 'cabinClass']) {
    const value = params.get(key)
    if (value) keep.set(key, value)
  }
  return `/flights?${keep.toString()}`
}

/** "Sun 10 Jan 2027 · 2 adults, 1 child · Economy". */
export function tripLabel(query: FlightSearchQuery, dayLabel: (iso: string) => string): string {
  const dates = query.returnDate
    ? `${dayLabel(query.departureDate)} – ${dayLabel(query.returnDate)}`
    : dayLabel(query.departureDate)
  return `${dates} · ${passengerLabel(query.adults, query.children, query.infants)} · ${CABIN_LABELS[query.cabinClass]}`
}

/** Passengers of a detail or compare url; defaults to one adult. */
export function readPassengers(params: URLSearchParams): PassengerCounts {
  const toCount = (key: string, fallback: number) => {
    const parsed = Number(params.get(key))
    return Number.isInteger(parsed) && parsed >= 0 ? parsed : fallback
  }
  return {
    adults: Math.max(1, toCount('adults', 1)),
    children: toCount('children', 0),
    infants: toCount('infants', 0),
  }
}
