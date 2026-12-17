import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Button,
  ConfirmDialog,
  ErrorMessage,
  FormField,
  Pagination,
  RatingInput,
  Skeleton,
  Stars,
  Textarea,
  useToast,
} from '../../components'
import { useAuth } from '../../auth/auth-context'
import { ApiError } from '../../api/client'
import { useAsync } from '../../hooks/useAsync'
import {
  MAX_COMMENT_LENGTH,
  createReview,
  deleteReview,
  getReviewEligibility,
  listReviews,
  updateReview,
  type Review,
  type ReviewRating,
  type ReviewTarget,
} from '../../api/reviews'

const PAGE_SIZE = 5

function formatDate(iso: string): string {
  const date = new Date(iso)
  return Number.isNaN(date.getTime())
    ? ''
    : date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

/**
 * Review list, average rating and review form of a hotel or package
 * (WBS-12.2, FR-55 to FR-57, scenarios SC-04, SC-05, SC-12, SC-10).
 *
 * - The average is ours, from the published reviews of completed bookings. The
 *   provider's own score is a different number and is labelled as such.
 * - Anyone can read. The form appears only when the backend says the
 *   signed-in traveller has a completed, not yet reviewed booking
 *   (`/reviews/eligibility`); otherwise the reason is shown instead.
 * - An administrator sees a Delete button on each review; a deleted review
 *   disappears from the list and the average (FR-40).
 *
 * `hotelId` is null for a hotel that is not stored locally yet; such a hotel
 * cannot have a review, so nothing is requested for it.
 */
export function ReviewSection({
  hotelId,
  packageId,
  ourRating,
  providerRating,
  subject = 'hotel',
}: {
  hotelId?: number | null
  packageId?: number | null
  /** Shown while there is nothing to load, e.g. a hotel without a local record. */
  ourRating?: ReviewRating | null
  providerRating?: number | null
  subject?: 'hotel' | 'package'
}) {
  const { isAuthenticated, isAdmin } = useAuth()
  const { showToast } = useToast()
  const target: ReviewTarget | null =
    hotelId != null ? { hotelId } : packageId != null ? { packageId } : null
  const targetKey = JSON.stringify(target)

  const [page, setPage] = useState(0)
  const [writing, setWriting] = useState(false)
  // true while the form holds the traveller's existing review instead of a new one
  const [editing, setEditing] = useState(false)
  const [rating, setRating] = useState(0)
  const [comment, setComment] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [toDelete, setToDelete] = useState<Review | null>(null)
  const [deleting, setDeleting] = useState(false)

  const reviews = useAsync(() => listReviews(target as ReviewTarget, page, PAGE_SIZE), [targetKey, page], {
    enabled: target !== null,
  })
  const eligibility = useAsync(() => getReviewEligibility(target as ReviewTarget), [targetKey, isAuthenticated], {
    enabled: target !== null && isAuthenticated,
  })

  const mine = eligibility.data?.myReview ?? null

  const summary: ReviewRating = reviews.data?.rating ?? ourRating ?? { average: null, count: 0 }
  const list = reviews.data?.content ?? []

  const startEditing = () => {
    if (!mine) return
    setRating(mine.rating)
    setComment(mine.comment)
    setFormError(null)
    setEditing(true)
    setWriting(true)
  }

  const closeForm = () => {
    setWriting(false)
    setEditing(false)
    setRating(0)
    setComment('')
    setFormError(null)
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const bookingId = eligibility.data?.bookingId
    if (editing ? mine == null : bookingId == null) return
    if (rating < 1) {
      setFormError('Choose a rating from 1 to 5 stars.')
      return
    }
    if (comment.trim() === '') {
      setFormError('Write a few words about your stay.')
      return
    }
    setSubmitting(true)
    setFormError(null)
    try {
      if (editing && mine) {
        await updateReview(mine.id, { rating, comment: comment.trim() })
        showToast('Your review was updated.', 'success')
      } else {
        await createReview({ bookingId: bookingId as number, rating, comment: comment.trim() })
        showToast('Thank you, your review is published.', 'success')
        setPage(0)
      }
      closeForm()
      reviews.reload()
      eligibility.reload()
    } catch (cause) {
      setFormError(
        cause instanceof ApiError ? cause.message : 'Your review could not be saved. Try again.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  const confirmDelete = async () => {
    if (!toDelete) return
    setDeleting(true)
    try {
      await deleteReview(toDelete.id)
      showToast('The review was deleted.', 'success')
      setToDelete(null)
      reviews.reload()
    } catch (cause) {
      showToast(cause instanceof ApiError ? cause.message : 'The review could not be deleted.', 'error')
      setToDelete(null)
    } finally {
      setDeleting(false)
    }
  }

  const noun = subject === 'package' ? 'package' : 'hotel'

  return (
    <div className="reviews">
      <div className="reviews__summary">
        <p className="rating-big" aria-label="Average rating">
          {summary.average === null ? '—' : summary.average.toFixed(1)}
        </p>
        <div>
          {summary.average !== null ? <Stars value={summary.average} label={`${summary.average.toFixed(1)} out of 5`} /> : null}
          <p className="field__hint">
            {summary.average === null
              ? 'Our own reviews start once travellers with a completed booking write them.'
              : `of 5 · ${summary.count} review${summary.count === 1 ? '' : 's'} from completed bookings`}
            {providerRating
              ? ` · the provider's own score is ${providerRating.toFixed(1)} and is a different number`
              : ''}
          </p>
        </div>
      </div>

      {target === null ? (
        <p className="field__hint">
          This {noun} has no booking with us yet, so it cannot have reviews.
        </p>
      ) : (
        <>
          {/* who may write */}
          {!isAuthenticated ? (
            <p>
              <Link to="/login">Log in</Link> to review a {noun} you have stayed at.
            </p>
          ) : eligibility.data?.eligible ? (
            writing ? null : (
              <Button variant="accent" onClick={() => setWriting(true)}>
                Write a review
              </Button>
            )
          ) : eligibility.data?.reason === 'ALREADY_REVIEWED' ? (
            <>
              <p className="field__hint">You have already reviewed this {noun}. Thank you!</p>
              {mine && !writing ? (
                <Button variant="secondary" size="sm" onClick={startEditing}>
                  Edit my review
                </Button>
              ) : null}
            </>
          ) : eligibility.data?.reason === 'NO_COMPLETED_BOOKING' ? (
            <p className="field__hint">
              You can review this {noun} after a booking of yours for it is completed.
            </p>
          ) : null}

          {writing && (eligibility.data?.eligible || (editing && mine)) ? (
            <form className="review-form" onSubmit={submit} noValidate>
              <h3>{editing ? 'Edit your review' : 'Your review'}</h3>
              <FormField id="review-rating" label="Rating" required>
                <RatingInput legend="Rating" value={rating} onChange={setRating} />
              </FormField>
              <FormField id="review-comment" label="Comment" required hint={`${comment.length} / ${MAX_COMMENT_LENGTH}`}>
                <Textarea
                  id="review-comment"
                  rows={4}
                  maxLength={MAX_COMMENT_LENGTH}
                  value={comment}
                  onChange={(event) => setComment(event.target.value)}
                />
              </FormField>
              {formError ? (
                <p className="field__error" role="alert">
                  {formError}
                </p>
              ) : null}
              <div className="review-form__actions">
                <Button type="submit" loading={submitting}>
                  {editing ? 'Save changes' : 'Publish review'}
                </Button>
                <Button variant="secondary" onClick={closeForm} disabled={submitting}>
                  Cancel
                </Button>
              </div>
            </form>
          ) : null}

          {reviews.loading ? (
            <Skeleton lines={3} height={16} />
          ) : reviews.error ? (
            <ErrorMessage message={reviews.error} onRetry={reviews.reload} />
          ) : list.length === 0 ? (
            <p className="field__hint">No reviews yet.</p>
          ) : (
            <ul className="review-list">
              {list.map((review) => (
                <li key={review.id} className="review">
                  <div className="review__head">
                    <Stars value={review.rating} />
                    <strong>{review.authorName}</strong>
                    <span className="field__hint">{formatDate(review.createdAt)}</span>
                    {isAdmin ? (
                      <Button variant="ghost" size="sm" onClick={() => setToDelete(review)}>
                        Delete review
                      </Button>
                    ) : null}
                  </div>
                  <p className="review__comment">{review.comment}</p>
                </li>
              ))}
            </ul>
          )}

          {reviews.data && reviews.data.totalPages > 1 ? (
            <Pagination page={page + 1} pageCount={reviews.data.totalPages} onChange={(next) => setPage(next - 1)} />
          ) : null}
        </>
      )}

      <ConfirmDialog
        open={toDelete !== null}
        title="Delete this review?"
        message={`The review by ${toDelete?.authorName ?? 'this traveller'} disappears from the page and the average. This cannot be undone, and its author cannot write another review for this ${noun}.`}
        confirmLabel="Delete review"
        loading={deleting}
        onConfirm={confirmDelete}
        onClose={() => setToDelete(null)}
      />
    </div>
  )
}
