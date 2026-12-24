/**
 * Hotels module endpoints (WBS-3.1 / WBS-3.2, FR-10 to FR-12).
 *
 * The types mirror the contract in the Software Design Report section 5.3.
 * Two rules from that contract show up here and must not be smoothed over in
 * the user interface:
 *  - `ourRating` is the average of our own reviews and `providerRating` is the
 *    provider's own score on its own scale; they are different numbers and are
 *    always labelled separately,
 *  - `fallbackData: true` means the external provider could not answer and the
 *    page was served from seeded data, so the user has to be told.
 */
import { findCountry } from './geocoding'
import { api } from './client'
import type { AmenityCode } from './types'

export type BoardType =
  | 'ROOM_ONLY'
  | 'BREAKFAST'
  | 'HALF_BOARD'
  | 'FULL_BOARD'
  | 'ALL_INCLUSIVE'
  | 'UNKNOWN'

export const BOARD_TYPE_LABELS: Record<BoardType, string> = {
  ROOM_ONLY: 'Room only',
  BREAKFAST: 'Breakfast included',
  HALF_BOARD: 'Half board',
  FULL_BOARD: 'Full board',
  ALL_INCLUSIVE: 'All inclusive',
  UNKNOWN: 'Board not stated',
}

export const HOTEL_SORT_OPTIONS = [
  { value: 'PRICE_ASC', label: 'Price, lowest first' },
  { value: 'PRICE_DESC', label: 'Price, highest first' },
  { value: 'RATING_DESC', label: 'Rating, highest first' },
  { value: 'STARS_DESC', label: 'Stars, highest first' },
  { value: 'NAME_ASC', label: 'Name, A to Z' },
] as const

export type HotelSortOption = (typeof HOTEL_SORT_OPTIONS)[number]['value']

export interface RoomOffer {
  /** Short-lived provider token; passed to the booking API, never stored. */
  offerId: string
  roomName: string
  boardType: BoardType
  boardName?: string | null
  maxOccupancy?: number | null
  nightlyAmount: number
  totalAmount: number
  /** Currency the provider returned; the platform never converts it. */
  currency: string
  refundable: boolean
  freeCancellationUntil?: string | null
}

export interface OurRating {
  /** Null until the reviews module (WBS-12.1) exists for this hotel. */
  average: number | null
  count: number
}

export interface HotelSummary {
  /** Set only for hotels already stored locally. */
  hotelId: number | null
  source: string
  externalId: string
  name: string
  city?: string | null
  countryCode?: string | null
  address?: string | null
  /** Position of the hotel when the provider gives one; without it the map shows the city only. */
  latitude?: number | null
  longitude?: number | null
  stars?: number | null
  /** 1 to 5, computed inside this result set. */
  priceLevel?: number | null
  mainPhotoUrl?: string | null
  thumbnailUrl?: string | null
  ourRating: OurRating
  providerRating?: number | null
  providerReviewCount?: number | null
  amenities: string[]
  offer: RoomOffer
}

export type HotelCatalogItem = Omit<HotelSummary, 'offer'> & { offer?: RoomOffer }

export interface HotelSearchResult {
  content: HotelSummary[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  /** Nights the prices were calculated for. */
  nights: number
  /** True when the provider failed and seeded data was served (FR-13). */
  fallbackData: boolean
}

/** One photograph of the hotel; the caption becomes the alt text. */
export interface HotelImage {
  url: string
  caption?: string | null
}

/** Something near the hotel, with the distance the provider reports. */
export interface Landmark {
  name: string
  category?: string | null
  distanceKm?: number | null
}

export interface HotelDetail {
  hotelId: number | null
  source: string
  externalId: string
  name: string
  city?: string | null
  countryCode?: string | null
  address?: string | null
  latitude?: number | null
  longitude?: number | null
  stars?: number | null
  mainPhotoUrl?: string | null
  thumbnailUrl?: string | null
  ourRating: OurRating
  providerRating?: number | null
  providerReviewCount?: number | null
  amenities: string[]
  /** Plain text: the backend strips the provider's HTML before it reaches us. */
  description?: string | null
  /** Gallery in the provider's own order; empty when it supplies none. */
  images?: HotelImage[] | null
  /** Nearest first. */
  landmarks?: Landmark[] | null
  /** Room options, cheapest first. */
  rooms: RoomOffer[]
  nights: number
  fallbackData: boolean
}

export interface HotelSearchQuery {
  city: string
  countryCode?: string
  checkIn: string
  checkOut: string
  adults: number
  rooms: number
  currency?: string
  minPrice?: number
  maxPrice?: number
  minRating?: number
  stars?: number[]
  amenities?: AmenityCode[] | string[]
  boardType?: BoardType
  sort?: HotelSortOption
  page?: number
  size?: number
}

export interface HotelCatalogSelection {
  source: string
  externalId: string
  search: Pick<
    HotelSearchQuery,
    'city' | 'countryCode' | 'checkIn' | 'checkOut' | 'adults' | 'rooms' | 'currency'
  >
}

export function getAdminHotelCatalog(): Promise<HotelCatalogItem[]> {
  return api.get<HotelCatalogItem[]>('/admin/hotels')
}

export function storeHotelFromSearch(
  selection: HotelCatalogSelection,
): Promise<HotelCatalogItem> {
  return api.post<HotelCatalogItem>('/admin/hotels/select', selection)
}

export async function searchHotels(query: HotelSearchQuery): Promise<HotelSearchResult> {
  // without a country the provider refuses the search and the page falls back to example stays
  const countryCode = query.countryCode || (await findCountry(query.city))
  return api.get<HotelSearchResult>('/hotels/search', {
    auth: false,
    query: {
      city: query.city,
      countryCode,
      checkIn: query.checkIn,
      checkOut: query.checkOut,
      adults: query.adults,
      rooms: query.rooms,
      currency: query.currency,
      minPrice: query.minPrice,
      maxPrice: query.maxPrice,
      minRating: query.minRating,
      stars: query.stars,
      amenities: query.amenities as string[] | undefined,
      boardType: query.boardType,
      sort: query.sort,
      page: query.page,
      size: query.size,
    },
  })
}

export interface HotelOffersQuery {
  checkIn: string
  checkOut: string
  adults: number
  rooms?: number
  currency?: string
}

export function getHotelOffers(
  source: string,
  externalId: string,
  query: HotelOffersQuery,
): Promise<HotelDetail> {
  return api.get<HotelDetail>(
    `/hotels/offers/${encodeURIComponent(source)}/${encodeURIComponent(externalId)}`,
    { auth: false, query: { ...query } },
  )
}
