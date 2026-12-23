/**
 * Booking endpoints (WBS-6.1 / WBS-6.2).
 *
 * The API scopes every booking operation to the authenticated user.
 */
import { api } from './client'
import type { BookingItemType, BookingStatus } from './types'

/** What the traveller saw when booking. Every field is optional: the backend stores it as free JSON. */
export interface FareConditions {
  checkedBags: number
  carryOnBags: number
  changeAllowed: boolean | null
  changePenalty: number | null
  refundAllowed: boolean | null
  refundPenalty: number | null
}

export interface BookingSnapshot {
  adultCount?: number
  childCount?: number
  hotelName?: string
  packageTitle?: string
  city?: string
  source?: string
  externalId?: string
  roomName?: string
  /** Where the hotel is, kept when it was booked so the booking page can show it on a map. */
  latitude?: number
  longitude?: number
  address?: string
  countryCode?: string
  boardType?: string
  rooms?: number
  nights?: number
  nightlyAmount?: number
  refundable?: boolean
  fallbackData?: boolean
  freeCancellationUntil?: string | null
  /** A flight: how it is named and what it flies. */
  flightName?: string
  route?: string
  flightNumbers?: string
  flightDepartureAt?: string
  flightArrivalAt?: string
  returnRoute?: string
  returnFlightName?: string
  returnFlightNumbers?: string
  returnFlightDepartureAt?: string
  returnFlightArrivalAt?: string
  returnFlightDurationMinutes?: number
  returnFlightStops?: number
  originCountryCode?: string
}

export interface Booking {
  id: number
  bookingNumber: string
  itemType: BookingItemType
  hotelId: number | null
  packageId: number | null
  externalOfferId: string | null
  status: BookingStatus
  travelerCount: number
  serviceStartDate: string
  serviceEndDate: string
  totalAmount: number
  currency: string
  snapshotDetails: BookingSnapshot | null
  /** What a flight fare allows when it was booked (refund, change, bags). Null for other items. */
  fareConditions?: FareConditions | null
  expiresAt: string
  cancelledAt: string | null
  /** Why it expired: PAYMENT_TIME_EXPIRED, FLIGHT_UNAVAILABLE or HOTEL_UNAVAILABLE. */
  statusReason?: string | null
  createdAt: string
}

export interface CreateBookingRequest {
  itemType: BookingItemType
  hotelId?: number | null
  packageId?: number | null
  startingOptionKey?: string | null
  externalOfferId?: string | null
  travelerCount: number
  adultCount?: number
  childCount?: number
  serviceStartDate: string
  serviceEndDate: string
  totalAmount: number
  currency: string
  snapshotDetails: BookingSnapshot
}

export function createBooking(request: CreateBookingRequest): Promise<Booking> {
  return api.post<Booking>('/bookings', request, { auth: true })
}

export function getBooking(id: number): Promise<Booking> {
  return api.get<Booking>(`/bookings/${id}`, { auth: true })
}

export function listBookings(): Promise<Booking[]> {
  return api.get<Booking[]>('/bookings', { auth: true })
}

/** Removes a completed, cancelled or expired booking from the traveller's list; the booking itself is kept. */
export function deleteBooking(id: number): Promise<void> {
  return api.delete<void>(`/bookings/${id}`, { auth: true })
}

/** Saves the order the traveller gave My bookings: the ids from top to bottom. */
export function saveBookingOrder(ids: number[]): Promise<void> {
  return api.put<void>('/bookings/order', { bookingIds: ids }, { auth: true })
}

export function cancelBooking(id: number): Promise<Booking> {
  return api.post<Booking>(`/bookings/${id}/cancel`, undefined, { auth: true })
}

/** What cancelling a booking would do, read before the traveller confirms. Changes nothing. */
export interface CancellationPreview {
  cancellable: boolean
  paid: boolean
  /** What goes back to the traveller; 0 when nothing was paid or a fare penalty keeps it all. */
  refundAmount: number
  currency: string
}

export function previewCancellation(id: number): Promise<CancellationPreview> {
  return api.get<CancellationPreview>(`/bookings/${id}/cancellation-preview`, { auth: true })
}
