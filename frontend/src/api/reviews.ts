import { api } from './client'

/**
 * Reviews and ratings (WBS-12.1 backend, WBS-12.2 pages; FR-40, FR-55 to FR-57).
 * The types mirror `Review*Response` in the backend.
 *
 * The rules (glossary 4.5) are enforced by the backend: a review needs a
 * COMPLETED booking, one review per booking and per hotel/package, and a
 * deleted review still blocks a new one. The page only asks `eligibility`
 * to decide whether to show the form.
 */

export type ReviewTarget = { hotelId: number } | { packageId: number }

export interface ReviewRating {
  /** Mean of the PUBLISHED ratings; null when there is no review yet. */
  average: number | null
  count: number
}

export interface Review {
  id: number
  rating: number
  comment: string
  /** First name and the initial of the last name, "Elif K.". */
  authorName: string
  hotelId: number | null
  packageId: number | null
  status: 'PUBLISHED' | 'DELETED'
  createdAt: string
}

export interface ReviewPage {
  content: Review[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  /** Over every published review of the target, not only this page. */
  rating: ReviewRating
}

export interface ReviewEligibility {
  eligible: boolean
  /** The completed booking the review will be written for. */
  bookingId: number | null
  reason: 'NO_COMPLETED_BOOKING' | 'ALREADY_REVIEWED' | null
  /** The caller's own published review, when `reason` is ALREADY_REVIEWED; it can be edited. */
  myReview?: Review | null
}

export interface CreateReviewPayload {
  bookingId: number
  rating: number
  comment: string
}

export const MAX_COMMENT_LENGTH = 2000

export function listReviews(target: ReviewTarget, page = 0, size = 5): Promise<ReviewPage> {
  return api.get<ReviewPage>('/reviews', { auth: false, query: { ...target, page, size } })
}

export function getReviewEligibility(target: ReviewTarget): Promise<ReviewEligibility> {
  return api.get<ReviewEligibility>('/reviews/eligibility', { query: { ...target } })
}

export function createReview(payload: CreateReviewPayload): Promise<Review> {
  return api.post<Review>('/reviews', payload)
}

export interface UpdateReviewPayload {
  rating: number
  comment: string
}

/** The author changes the rating and the text of their own published review. */
export function updateReview(id: number, payload: UpdateReviewPayload): Promise<Review> {
  return api.put<Review>(`/reviews/${id}`, payload)
}

export function deleteReview(id: number): Promise<Review> {
  return api.delete<Review>(`/reviews/${id}`)
}
