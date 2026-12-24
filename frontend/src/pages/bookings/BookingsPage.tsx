import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { deleteBooking, listBookings, saveBookingOrder, type Booking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import { getReviewEligibility } from '../../api/reviews'
import {
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  PageHeader,
  PriceTag,
  SegmentedTabs,
  Skeleton,
  StatusBadge,
  useToast,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import {
  bookingGroup,
  bookingSubtitle,
  bookingTitle,
  expiredReason,
  formatDeadline,
  formatDate,
  isPayable,
  reviewPath,
} from './booking-view'
import { inOrder, moved } from './booking-order'
import { CancelBookingDialog } from './CancelBookingDialog'
import { AddToCalendarButton } from '../home/AddToCalendarButton'
import { bookingKey } from '../home/calendar-store'

const FILTERS = [
  { value: 'all', label: 'All' },
  { value: 'upcoming', label: 'Upcoming' },
  { value: 'past', label: 'Past' },
  { value: 'cancelled', label: 'Cancelled and expired' },
]

/** The reviews the traveller wrote already, by the page each booking is reviewed on (the address of reviewPath). */
function useReviewed(bookings: Booking[] | null, today: string): Record<string, boolean> {
  const [reviewed, setReviewed] = useState<Record<string, boolean>>({})
  const asked = useRef(new Set<string>())
  useEffect(() => {
    for (const booking of bookings ?? []) {
      const path = reviewPath(booking, today)
      if (!path || asked.current.has(path)) continue
      const target =
        booking.itemType === 'PACKAGE' && booking.packageId != null
          ? { packageId: booking.packageId }
          : booking.hotelId != null
            ? { hotelId: booking.hotelId }
            : null
      if (!target) continue
      asked.current.add(path)
      getReviewEligibility(target)
        .then((eligibility) => {
          if (eligibility.myReview) setReviewed((current) => ({ ...current, [path]: true }))
        })
        .catch(() => undefined)
    }
  }, [bookings, today])
  return reviewed
}

/** My bookings (design flow screen 15, FR-24, FR-25). */
export function BookingsPage() {
  const { data, error, reload } = useAsync(() => listBookings(), [])
  const [filter, setFilter] = useState('all')
  const [toCancel, setToCancel] = useState<Booking | null>(null)
  const [toDelete, setToDelete] = useState<Booking | null>(null)
  const [openId, setOpenId] = useState<number | null>(null)
  const [deleting, setDeleting] = useState(false)
  // the order just given, kept until the list is read again (the server has it by then)
  const [pending, setPending] = useState<{ base: Booking[]; ids: number[] } | null>(null)
  const { showToast } = useToast()
  // read once, so that rendering stays pure; en-CA writes yyyy-mm-dd
  const [openedAt] = useState(() => new Date())
  const today = openedAt.toLocaleDateString('en-CA')

  const reviewed = useReviewed(data ?? null, today)

  const closeDialog = useCallback(() => setToCancel(null), [])
  const afterCancel = () => {
    setToCancel(null)
    reload()
  }

  const removeBooking = async () => {
    if (!toDelete) return
    setDeleting(true)
    try {
      await deleteBooking(toDelete.id)
      showToast('Booking removed from your list.', 'success')
      setToDelete(null)
      reload()
    } catch (cause) {
      showToast(cause instanceof ApiError ? cause.message : 'The booking could not be deleted.', 'error')
    }
    setDeleting(false)
  }

  const header = <PageHeader title="My bookings" />

  if (error) {
    return (
      <>
        {header}
        <ErrorMessage message={error} onRetry={reload} />
      </>
    )
  }

  // the old list stays on screen while it is read again
  if (!data) {
    return (
      <>
        {header}
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  if (data.length === 0) {
    return (
      <>
        {header}
        <EmptyState
          title="No bookings yet"
          description="The stays you book appear here."
          action={<Link to="/hotels">Search stays</Link>}
        />
      </>
    )
  }

  const ordered = pending && pending.base === data ? inOrder(data, pending.ids) : data
  const inGroup = (group: string) =>
    group === 'all' ? ordered : ordered.filter((booking) => bookingGroup(booking, today) === group)
  const shown = inGroup(filter)
  const move = async (booking: Booking, step: -1 | 1) => {
    const next = moved(ordered, shown, booking.id, step)
    setPending({ base: data, ids: next })
    try {
      await saveBookingOrder(next)
    } catch (cause) {
      setPending(null)
      showToast(cause instanceof ApiError ? cause.message : 'The order could not be saved.', 'error')
    }
  }

  const renderActions = (booking: Booking) => {
    const index = shown.indexOf(booking)
    const finished =
      booking.status === 'COMPLETED' || booking.status === 'CANCELLED' || booking.status === 'EXPIRED'
    return (
      <div className="booking-actions-cell">
        {isPayable(booking, openedAt) ? (
          <>
            <Link to={`/checkout/${booking.id}`}>Pay now</Link>
            <Button variant="secondary" size="sm" onClick={() => setToCancel(booking)}>
              Cancel
            </Button>
          </>
        ) : (
          <>
            <Link to={`/bookings/${booking.id}`}>Details</Link>
            {booking.status === 'CONFIRMED' || booking.status === 'COMPLETED' ? (
              <AddToCalendarButton calendarKey={bookingKey(booking.id)} />
            ) : null}
            {reviewPath(booking, today) ? (
              <Link className="booking-review-link" to={reviewPath(booking, today) as string}>
                {reviewed[reviewPath(booking, today) as string] ? 'Edit review' : 'Write a review'}
              </Link>
            ) : null}
          </>
        )}
        {finished ? (
          <span className="booking-delete">
            <Button variant="secondary" size="sm" onClick={() => setToDelete(booking)}>
              Delete
            </Button>
          </span>
        ) : null}
        <span className="booking-move" role="group" aria-label={`Move ${booking.bookingNumber}`}>
          <button type="button" aria-label="Move up" disabled={index <= 0} onClick={() => move(booking, -1)}>
            ↑
          </button>
          <button
            type="button"
            aria-label="Move down"
            disabled={index < 0 || index >= shown.length - 1}
            onClick={() => move(booking, 1)}
          >
            ↓
          </button>
        </span>
      </div>
    )
  }

  return (
    <div className="bookings-page">
      {header}
      <SegmentedTabs
        label="Filter bookings"
        options={FILTERS.map((option) => ({ ...option, count: inGroup(option.value).length }))}
        value={filter}
        onChange={setFilter}
      />
      {shown.length === 0 ? (
        <EmptyState title="No bookings in this group" />
      ) : (
        <ul className="booking-list" aria-label="My bookings">
          {shown.map((booking) => {
            const open = openId === booking.id
            return (
              <li
                key={booking.id}
                // the link to write a review shows without opening the row, until the review is written
                className={`booking-item${open ? ' is-open' : ''}${reviewPath(booking, today) && !reviewed[reviewPath(booking, today) as string] ? ' has-review' : ''}`}
              >
                <button
                  type="button"
                  className="booking-item__head"
                  aria-expanded={open}
                  onClick={() => setOpenId(open ? null : booking.id)}
                >
                  <span className="booking-item__date">{formatDate(booking.serviceStartDate)}</span>
                  <span className="booking-item__name">
                    <b>{bookingTitle(booking)}</b>
                    <span className="stay-row__per">{bookingSubtitle(booking)}</span>
                  </span>
                  <span className="booking-item__ref">{booking.bookingNumber}</span>
                  <span className="booking-item__status">
                    <StatusBadge domain="booking" value={booking.status} />
                    {expiredReason(booking) ? (
                      <small className="booking-reason">{expiredReason(booking)}</small>
                    ) : null}
                    {isPayable(booking, new Date()) ? (
                      <small className="booking-reason">Pay by {formatDeadline(booking.expiresAt)}</small>
                    ) : null}
                  </span>
                  <PriceTag
                    amount={booking.totalAmount}
                    currency={booking.currency}
                    unit={booking.status === 'PENDING_PAYMENT' ? ' due' : undefined}
                  />
                  <span className="booking-item__chevron" aria-hidden="true">
                    ⌄
                  </span>
                </button>
                {renderActions(booking)}
              </li>
            )
          })}
        </ul>
      )}
      <CancelBookingDialog booking={toCancel} onClose={closeDialog} onDone={afterCancel} />
      <ConfirmDialog
        open={toDelete !== null}
        title="Delete booking?"
        message={
          toDelete
            ? `${bookingTitle(toDelete)} (${toDelete.bookingNumber}) will be removed from My bookings.`
            : ''
        }
        confirmLabel="Delete booking"
        cancelLabel="Keep it"
        loading={deleting}
        onConfirm={removeBooking}
        onClose={() => setToDelete(null)}
      />
    </div>
  )
}
