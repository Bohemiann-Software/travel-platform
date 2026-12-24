import { api } from './client'

/**
 * Flight API (WBS-2.3). The types mirror the backend DTOs in
 * `backend/src/main/java/com/travelplatform/dto/response/Flight*Response.java`.
 *
 * Money arrives as numbers in the currency the provider returned; the
 * platform never converts currencies. Local departure/arrival times arrive
 * without an offset (`2027-01-10T08:30:00`) and must be shown as written.
 */

export type CabinClass = 'ECONOMY' | 'PREMIUM_ECONOMY' | 'BUSINESS' | 'FIRST'
export type FlightSortOption = 'PRICE_ASC' | 'DURATION_ASC' | 'DEPARTURE_ASC' | 'BEST_VALUE'
export type DepartureTime = 'NIGHT' | 'MORNING' | 'AFTERNOON' | 'EVENING'

export const CABIN_LABELS: Record<CabinClass, string> = {
  ECONOMY: 'Economy',
  PREMIUM_ECONOMY: 'Premium economy',
  BUSINESS: 'Business',
  FIRST: 'First',
}

export const DEPARTURE_TIME_LABELS: Record<DepartureTime, string> = {
  MORNING: 'Morning',
  AFTERNOON: 'Afternoon',
  EVENING: 'Evening',
  NIGHT: 'Night',
}

export interface FlightSegment {
  originCode: string
  originTimeZone: string | null
  destinationCode: string
  destinationTimeZone: string | null
  departingAt: string
  arrivingAt: string
  departingAtLocal: string
  arrivingAtLocal: string
  carrierName: string
  carrierCode: string
  flightNumber: string
  aircraft: string | null
}

export interface FlightSlice {
  originCode: string
  destinationCode: string
  departingAt: string
  arrivingAt: string
  departingAtLocal: string
  arrivingAtLocal: string
  durationMinutes: number
  stops: number
  stopAirports: string[]
  segments: FlightSegment[]
}

export interface FlightConditions {
  checkedBags: number
  carryOnBags: number
  changeAllowed: boolean | null
  changePenalty: number | null
  refundAllowed: boolean | null
  refundPenalty: number | null
}

export interface FlightOffer {
  offerId: string
  source: string
  airlineName: string
  airlineCode: string
  totalAmount: number
  /** Total divided by all passengers: an average, not a per-type fare. */
  pricePerPassenger: number
  currency: string
  expiresAt: string | null
  totalDurationMinutes: number
  stops: number
  slices: FlightSlice[]
  conditions: FlightConditions | null
}

export interface FlightHighlight {
  offerId: string
  pricePerPassenger: number
  durationMinutes: number
}

export interface AirlineFacet {
  code: string
  name: string
  count: number
  cheapestPricePerPassenger: number
}

export interface FlightFacets {
  directCount: number
  oneStopCount: number
  twoOrMoreStopsCount: number
  airlines: AirlineFacet[]
  minPrice: number | null
  maxPrice: number | null
}

export interface FlightSearchResult {
  content: FlightOffer[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  totalUnfiltered: number
  currency: string
  dataSource: string
  /** True when the provider was unavailable and saved example fares are shown. */
  fallbackData: boolean
  fetchedAt: string | null
  highlights: {
    cheapest: FlightHighlight | null
    fastest: FlightHighlight | null
    bestValue: FlightHighlight | null
  } | null
  facets: FlightFacets | null
}

export interface Airport {
  code: string
  name: string
  city: string
  countryCode: string
  timeZone: string
}

export interface FlightSearchQuery {
  origin: string
  destination: string
  departureDate: string
  returnDate?: string
  adults: number
  children: number
  infants: number
  cabinClass: CabinClass
  maxStops?: number
  airlines: string[]
  minPrice?: number
  maxPrice?: number
  departureTimes: DepartureTime[]
  checkedBagIncluded?: boolean
  sort: FlightSortOption
  page: number
  size: number
}

export interface PassengerCounts {
  adults: number
  children: number
  infants: number
}

export function searchFlights(query: FlightSearchQuery): Promise<FlightSearchResult> {
  return api.get<FlightSearchResult>('/flights/search', {
    auth: false,
    query: { ...query },
  })
}

export function getFlightOffer(offerId: string, passengers: PassengerCounts): Promise<FlightOffer> {
  return api.get<FlightOffer>(`/flights/offers/${encodeURIComponent(offerId)}`, {
    auth: false,
    query: { ...passengers },
  })
}

export function searchAirports(query: string, limit = 8, country?: string): Promise<Airport[]> {
  return api.get<Airport[]>('/flights/airports', { auth: false, query: { query, limit, country } })
}
