/**
 * Itinerary endpoints (WBS-5.1 / WBS-5.2).
 *
 * The API scopes every trip operation to the authenticated user. Trip dates
 * and item times use ISO-8601 strings.
 */
import { api } from './client'

export type ItineraryItemType = 'FLIGHT' | 'HOTEL' | 'ACTIVITY'

export interface ItineraryItemResponse {
  id: number
  itemType: ItineraryItemType
  bookingId: number | null
  hotelId: number | null
  activityId: number | null
  title: string | null
  startTime: string | null
  notes: string | null
  /** What is needed to book this item later, as JSON; null for plain planning items. */
  bookingDraft?: string | null
  position: number
}

export interface TripDayResponse {
  id: number
  dayNumber: number
  dayDate: string
  items: ItineraryItemResponse[]
}

export interface TripResponse {
  id: number
  title: string
  destination: string
  startDate: string
  endDate: string
  days: TripDayResponse[]
}

export interface TripRequest {
  title: string
  destination: string
  startDate: string
  endDate: string
}

export interface ItineraryItemRequest {
  itemType?: ItineraryItemType
  bookingId?: number | null
  hotelId?: number | null
  activityId?: number | null
  title?: string | null
  startTime?: string | null
  notes?: string | null
  bookingDraft?: string | null
}

export function getTrips(): Promise<TripResponse[]> {
  return api.get<TripResponse[]>('/trips', { auth: true })
}

export function getTrip(tripId: number): Promise<TripResponse> {
  return api.get<TripResponse>(`/trips/${tripId}`, { auth: true })
}

export function createTrip(request: TripRequest): Promise<TripResponse> {
  return api.post<TripResponse>('/trips', request, { auth: true })
}

export function updateTrip(tripId: number, request: TripRequest): Promise<TripResponse> {
  return api.put<TripResponse>(`/trips/${tripId}`, request, { auth: true })
}

export async function deleteTrip(tripId: number): Promise<void> {
  await api.delete<null>(`/trips/${tripId}`, { auth: true })
}

export function addItineraryItem(
  tripId: number,
  dayNumber: number,
  request: ItineraryItemRequest,
): Promise<ItineraryItemResponse> {
  return api.post<ItineraryItemResponse>(
    `/trips/${tripId}/days/${dayNumber}/items`,
    request,
    { auth: true },
  )
}

export function updateItineraryItem(
  tripId: number,
  dayNumber: number,
  itemId: number,
  request: ItineraryItemRequest,
): Promise<ItineraryItemResponse> {
  return api.put<ItineraryItemResponse>(
    `/trips/${tripId}/days/${dayNumber}/items/${itemId}`,
    request,
    { auth: true },
  )
}

export async function removeItineraryItem(
  tripId: number,
  dayNumber: number,
  itemId: number,
): Promise<void> {
  await api.delete<null>(`/trips/${tripId}/days/${dayNumber}/items/${itemId}`, { auth: true })
}

export function reorderItineraryItems(
  tripId: number,
  dayNumber: number,
  itemIds: number[],
): Promise<ItineraryItemResponse[]> {
  return api.patch<ItineraryItemResponse[]>(
    `/trips/${tripId}/days/${dayNumber}/items/order`,
    { itemIds },
    { auth: true },
  )
}
