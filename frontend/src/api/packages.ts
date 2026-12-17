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
}

export interface PackageDeparture {
  departureDate: string
  capacity: number
  remainingCapacity?: number | null
}

export interface PackageFlight {
  flightId?: number | null
  origin?: string | null
  destination?: string | null
  airline?: string | null
}

export interface PackageResponse {
  id: number
  title: string
  destination: string
  description?: string | null
  durationDays: number
  pricePerPerson: number
  currency: string
  flightOrigin?: string | null
  flightDestination?: string | null
  airline?: string | null
  flights?: PackageFlight[] | null
  departures?: PackageDeparture[] | null
  ourRating?: ReviewRating | null
  hotels?: PackageHotel[] | null
  activities?: PackageActivity[] | null
}

export interface PackageRequest {
  title: string
  destination: string
  description?: string | null
  durationDays: number
  pricePerPerson: number
  currency: string
  flightOrigin?: string | null
  flightDestination?: string | null
  airline?: string | null
  flights?: PackageFlight[] | null
  departures: PackageDeparture[]
  hotels?: PackageHotel[] | null
  activities?: PackageActivity[] | null
}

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
  return api.get<PackageResponse>(`/packages/${id}`, { auth: false })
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
