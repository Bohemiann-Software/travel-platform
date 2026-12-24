/**
 * Package endpoints (WBS-4.1 / WBS-4.2).
 *
 * Public browsing uses destination and keyword filters. Package mutations are
 * restricted to admins by the backend and always send the stored JWT.
 */
import { api } from './client'
import type { ReviewRating } from './reviews'

export interface PackageHotel {
  hotelId: number
  name?: string | null
  nights: number
  displayOrder?: number
  /** Where the stop is and when; set by the admin, empty for a stop that should not be drawn on the map. */
  latitude?: number | null
  longitude?: number | null
  /** "HH:mm" */
  startTime?: string | null
  /** What the admin says about this stay in this package, and its photo addresses. */
  description?: string | null
  photoUrls?: string[] | null
  /** The hotel's own page and basics; filled by the backend, ignored when sent. */
  source?: string | null
  externalId?: string | null
  city?: string | null
  countryCode?: string | null
  address?: string | null
  stars?: number | null
  mainPhotoUrl?: string | null
}

/** What the admin wrote about one day of a package. */
export interface PackageDay {
  dayNumber: number
  title?: string | null
  body?: string | null
}

export interface PackageActivity {
  activityId: number
  name?: string | null
  city?: string | null
  description?: string | null
  dayNumber: number
  durationMinutes?: number | null
  price?: number | null
  currency?: string | null
  displayOrder?: number
  latitude?: number | null
  longitude?: number | null
  startTime?: string | null
  photoUrls?: string[] | null
}

export interface PackageDeparture {
  departureDate: string
  capacity: number
  remainingCapacity?: number | null
}

export interface PackageFlight {
  flightId?: number | null
  source?: string | null
  offerId?: string | null
  origin?: string | null
  destination?: string | null
  airline?: string | null
  flightNumber?: string | null
  departureAt?: string | null
  arrivalAt?: string | null
  durationMinutes?: number | null
  stops?: number | null
  displayOrder?: number
}

export interface PackageStartingOption {
  key?: string
  countryCode?: string | null
  departureDate: string
  capacity: number
  pricePerPerson: number
  doublePriceTotal?: number | null
  originalDoublePriceTotal?: number | null
  originalPricePerPerson?: number | null
  remainingCapacity?: number | null
  flight: PackageFlight
  returnFlight?: PackageFlight | null
}

export interface FlightCost {
  source: string
  offerId: string
  amount: number
  currency: string
}

export interface HotelQuote {
  amount: number
  currency: string
  checkIn: string
  checkOut: string
  rooms: number
}

export interface HotelCost {
  hotelId: number
  single: HotelQuote | null
  doubleOccupancy: HotelQuote | null
}

export interface PackageComponentCosts {
  flights: FlightCost[]
  hotels: HotelCost[]
}

/** True when every departure still to come has no seat left. An unknown seat count is not sold out. */
export function isSoldOut(item: PackageResponse, today = new Date().toLocaleDateString('en-CA')): boolean {
  const dates = item.startingOptions?.length ? item.startingOptions : (item.departures ?? [])
  const upcoming = dates.filter((date) => date.departureDate > today)
  return upcoming.length > 0 && upcoming.every((date) => date.remainingCapacity === 0)
}

export interface PackageResponse {
  id: number
  title: string
  destination: string
  description?: string | null
  coverImageUrl?: string | null
  durationDays: number
  pricePerPerson: number
  doublePriceTotal?: number | null
  originalDoublePriceTotal?: number | null
  currency: string
  flightOrigin?: string | null
  /** Two-letter code of the country the first flight starts in, when its airport is known. */
  originCountryCode?: string | null
  flightDestination?: string | null
  airline?: string | null
  flights?: PackageFlight[] | null
  departures?: PackageDeparture[] | null
  startingOptions?: PackageStartingOption[] | null
  ourRating?: ReviewRating | null
  hotels?: PackageHotel[] | null
  activities?: PackageActivity[] | null
  days?: PackageDay[] | null
  /** The admin put it on the opening page. */
  featured?: boolean
  /**
   * A package with a discount above zero is shown in its own row above the other packages on the opening page.
   * `pricePerPerson` is already the price after the discount; `originalPricePerPerson` is the price before it.
   */
  discountPercent?: number | null
  originalPricePerPerson?: number | null
}

export interface PackageRequest {
  title: string
  destination: string
  description?: string | null
  coverImageUrl?: string | null
  durationDays: number
  pricePerPerson: number
  doublePriceTotal?: number | null
  componentCosts?: PackageComponentCosts | null
  currency: string
  flightOrigin?: string | null
  flightDestination?: string | null
  airline?: string | null
  flights?: PackageFlight[] | null
  departures: PackageDeparture[]
  startingOptions?: PackageStartingOption[] | null
  hotels?: PackageHotel[] | null
  activities?: PackageActivity[] | null
  days?: PackageDay[] | null
  featured?: boolean
  /** 1 to 90; the price already has it taken off. */
  discountPercent?: number | null
}

export type PackageItineraryEntry =
  | { kind: 'flight'; displayOrder: number; flight: PackageFlight }
  | { kind: 'hotel'; displayOrder: number; hotel: PackageHotel }
  | { kind: 'activity'; displayOrder: number; activity: PackageActivity }

/** New API responses return flights; the fallback keeps older saved responses readable. */
export function getPackageFlights(
  packageItem: Pick<
    PackageResponse,
    'flights' | 'flightOrigin' | 'flightDestination' | 'airline'
  >,
): PackageFlight[] {
  if (packageItem.flights?.length) return packageItem.flights
  if (
    packageItem.flightOrigin?.trim() ||
    packageItem.flightDestination?.trim() ||
    packageItem.airline?.trim()
  ) {
    return [
      {
        origin: packageItem.flightOrigin,
        destination: packageItem.flightDestination,
        airline: packageItem.airline,
      },
    ]
  }
  return []
}

export function withStartingFlight(packageItem: PackageResponse, flight: PackageFlight | null, returnFlight: PackageFlight | null = null): PackageResponse {
  if (!flight) return packageItem
  const flights = getPackageFlights(packageItem)
  return {
    ...packageItem,
    flights: [{ ...flight, displayOrder: -1 }, ...flights,
      ...(returnFlight ? [{ ...returnFlight, displayOrder: Number.MAX_SAFE_INTEGER }] : [])],
  }
}

export function getPackageItinerary(
  packageItem: Pick<PackageResponse, 'flights' | 'flightOrigin' | 'flightDestination' | 'airline' | 'hotels' | 'activities'>,
): PackageItineraryEntry[] {
  const flights = getPackageFlights(packageItem)
  const hotels = packageItem.hotels ?? []
  const activities = packageItem.activities ?? []

  return [
    ...flights.map((flight, index) => ({
      kind: 'flight' as const,
      displayOrder: flight.displayOrder ?? index,
      flight,
    })),
    ...hotels.map((hotel, index) => ({
      kind: 'hotel' as const,
      displayOrder: hotel.displayOrder ?? flights.length + index,
      hotel,
    })),
    ...activities.map((activity, index) => ({
      kind: 'activity' as const,
      displayOrder: activity.displayOrder ?? flights.length + hotels.length + index,
      activity,
    })),
  ].sort((first, second) => first.displayOrder - second.displayOrder)
}

export interface PackageSearchQuery {
  destination?: string
  keyword?: string
}

export function searchPackages(query: PackageSearchQuery = {}): Promise<PackageResponse[]> {
  return api.get<PackageResponse[]>('/packages', {
    auth: false,
    query: {
      destination: query.destination,
      keyword: query.keyword,
    },
  })
}

export function getPackageById(id: number): Promise<PackageResponse> {
  // the token goes along: a traveller can still open a booked package that is off sale
  return api.get<PackageResponse>(`/packages/${id}`)
}

export async function getPackageComponentCosts(id: number): Promise<PackageComponentCosts | null> {
  const costs = await api.get<PackageComponentCosts | null | undefined>(`/packages/${id}/component-costs`, { auth: true })
  return costs ?? null
}

export function createPackage(request: PackageRequest): Promise<PackageResponse> {
  return api.post<PackageResponse>('/packages', request, { auth: true })
}

export function updatePackage(id: number, request: PackageRequest): Promise<PackageResponse> {
  return api.put<PackageResponse>(`/packages/${id}`, request, { auth: true })
}

export async function deletePackage(id: number): Promise<void> {
  await api.delete<null>(`/packages/${id}`, { auth: true })
}
