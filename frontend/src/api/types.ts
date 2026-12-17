/**
 * Shared API types.
 *
 * These mirror the backend DTOs in
 * `backend/src/main/java/com/travelplatform/dto`. Status values come from
 * `docs/glossary_v1.2.md` section 4 and must never be invented in the UI.
 * When `openapi.yaml` (WBS-13.4) lands, the module-specific types should be
 * generated from it; this file stays for the shared envelope and auth types.
 */

/** Envelope returned by every backend controller (`ApiResponse<T>`). */
export interface ApiResponse<T> {
  success: boolean
  message: string
  data: T | null
  timestamp?: string
}

/**
 * Role names as the UI talks about them (glossary v1.2 section 2.1). The
 * backend stores and returns them with the Spring Security prefix
 * (`ROLE_USER`, `ROLE_ADMIN`), so always compare with `hasRole` instead of
 * matching strings by hand.
 */
export type RoleType = 'USER' | 'ADMIN'

export const ROLE_PREFIX = 'ROLE_'

export function hasRole(roles: string[] | null | undefined, role: RoleType): boolean {
  if (!roles) return false
  return roles.includes(role) || roles.includes(`${ROLE_PREFIX}${role}`)
}

export interface UserResponse {
  id: number
  email: string
  firstName: string
  lastName: string
  phoneNumber?: string | null
  identityNumber?: string | null
  address?: string | null
  city?: string | null
  country?: string | null
  paymentProfileComplete?: boolean | null
  active?: boolean
  /** As returned by the backend: ROLE_USER, ROLE_ADMIN. */
  roles?: string[]
  createdAt?: string
  updatedAt?: string
}

export function isPaymentProfileComplete(user: UserResponse | null | undefined): boolean {
  if (!user) return false
  return Boolean(
    user.phoneNumber?.trim() &&
      user.identityNumber?.trim() &&
      user.address?.trim() &&
      user.city?.trim() &&
      user.country?.trim(),
  )
}

export interface UpdateProfileRequest {
  firstName: string
  lastName: string
  phoneNumber?: string
  identityNumber?: string
  address?: string
  city?: string
  country?: string
}

export interface AuthResponse {
  token: string
  tokenType: string
  user: UserResponse
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  email: string
  password: string
  firstName: string
  lastName: string
  phoneNumber?: string
}

export interface ForgotPasswordRequest {
  email: string
}

export interface ResetPasswordRequest {
  token: string
  newPassword: string
}

export interface HealthStatus {
  status: string
  service: string
  version: string
}

/** Glossary v1.2 section 4.1. */
export const BOOKING_STATUSES = [
  'PENDING_PAYMENT',
  'CONFIRMED',
  'COMPLETED',
  'CANCELLED',
  'EXPIRED',
] as const
export type BookingStatus = (typeof BOOKING_STATUSES)[number]

/** Glossary v1.2 section 4.2. */
export const PAYMENT_STATUSES = [
  'PENDING',
  'SUCCEEDED',
  'FAILED',
  'REFUND_PENDING',
  'REFUNDED',
  'REFUND_FAILED',
] as const
export type PaymentStatus = (typeof PAYMENT_STATUSES)[number]

/** Glossary v1.2 section 4.4. */
export const REVIEW_STATUSES = ['PUBLISHED', 'DELETED'] as const
export type ReviewStatus = (typeof REVIEW_STATUSES)[number]

/** Glossary v1.2 section 4.6. */
export const BOOKING_ITEM_TYPES = ['FLIGHT', 'HOTEL', 'PACKAGE'] as const
export type BookingItemType = (typeof BOOKING_ITEM_TYPES)[number]

export const ITINERARY_ITEM_TYPES = ['FLIGHT', 'HOTEL', 'ACTIVITY'] as const
export type ItineraryItemType = (typeof ITINERARY_ITEM_TYPES)[number]

export const TRAVEL_STYLES = ['RELAX', 'CULTURE', 'ADVENTURE', 'BUSINESS', 'FAMILY'] as const
export type TravelStyle = (typeof TRAVEL_STYLES)[number]

/** Amenity codes the hotels module maps the provider codes onto (ER v1.3). */
export const AMENITY_CODES = [
  'WIFI',
  'PARKING',
  'POOL',
  'BREAKFAST',
  'GYM',
  'SPA',
  'RESTAURANT',
  'AIR_CONDITIONING',
  'PET_FRIENDLY',
  'AIRPORT_SHUTTLE',
] as const
export type AmenityCode = (typeof AMENITY_CODES)[number]

export const AMENITY_LABELS: Record<AmenityCode, string> = {
  WIFI: 'Wi-Fi',
  PARKING: 'Parking',
  POOL: 'Swimming pool',
  BREAKFAST: 'Breakfast included',
  GYM: 'Fitness centre',
  SPA: 'Spa',
  RESTAURANT: 'Restaurant',
  AIR_CONDITIONING: 'Air conditioning',
  PET_FRIENDLY: 'Pets allowed',
  AIRPORT_SHUTTLE: 'Airport shuttle',
}
