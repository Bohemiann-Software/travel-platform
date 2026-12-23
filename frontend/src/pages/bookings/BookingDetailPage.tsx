import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getBooking } from '../../api/bookings'
import { getPackageById, withStartingFlight } from '../../api/packages'
import { PackageDays } from '../packages/PackageDays'
import { bookingFlights } from '../packages/package-booking-flights'
import { ReviewSection } from '../reviews/ReviewSection'
import {
  Button,
  ErrorMessage,
  PageHeader,
  PriceTag,
  Skeleton,
  StatusBadge,
  SummaryRail,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { bookingGroup, bookingSubtitle, bookingTitle, expiredReason, formatDate, isPayable, reviewPath } from './booking-view'
import { BookedPlaces } from './BookedPlaces'
import { CancelBookingDialog } from './CancelBookingDialog'

/** One booking of the signed-in traveller (WBS-6.2, FR-24, FR-25). */
export function BookingDetailPage() {
  const bookingId = Number(useParams().bookingId)
  const { data: booking, error, reload } = useAsync(() => getBooking(bookingId), [bookingId])
  const [cancelOpen, setCancelOpen] = useState(false)
  // a package booking shows the package itself: the days, what happens in them and the maps
  const packageId = booking?.itemType === 'PACKAGE' ? booking.packageId : null
  const packageData = useAsync(() => getPackageById(packageId ?? 0), [packageId], { enabled: packageId !== null })
  // read once, so that rendering stays pure
  const [openedAt] = useState(() => new Date())

  const closeDialog = useCallback(() => setCancelOpen(false), [])
  const afterCancel = () => {
    setCancelOpen(false)
    reload()
  }

  const back = (
    <p>
      <Link to="/bookings">My bookings</Link>
    </p>
  )

  if (error) {
    return (
      <>
        <PageHeader title="Booking" />
        <ErrorMessage message={error} onRetry={reload} />
        {back}
      </>
    )
  }

  // the old booking stays on screen while it is read again
  if (!booking) {
    return (
      <>
        <PageHeader title="Booking" />
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  const city = booking.snapshotDetails?.city
  const room = bookingSubtitle(booking)
  const review = reviewPath(booking, openedAt.toISOString().slice(0, 10))
  const source = booking.snapshotDetails?.source
  const externalId = booking.snapshotDetails?.externalId
  const hotelHref =
    booking.itemType === 'HOTEL' && source && externalId
      ? `/hotels/${encodeURIComponent(source)}/${encodeURIComponent(externalId)}?checkIn=${booking.serviceStartDate}&checkOut=${booking.serviceEndDate}&adults=${Math.max(1, booking.travelerCount)}`
      : null
  const { startingFlight, returnFlight } = bookingFlights(booking.itemType === 'PACKAGE' ? booking.snapshotDetails : null)

  return (
    <>
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <Link to="/bookings">My bookings</Link> / Booking details
      </nav>
      <PageHeader
        title={booking.bookingNumber}
        subtitle={`${bookingTitle(booking)}${city ? `, ${city}` : ''}`}
      />

      <div className="hotel-detail booking-detail">
        <div className="hotel-detail__main">
          <section className="booking-rail" aria-labelledby="stay">
            <h2 id="stay" className="booking-rail__title">
              {booking.itemType === 'PACKAGE' ? 'Your package' : 'Your stay'}
            </h2>
            <dl className="booking-facts">
              <dt>Dates</dt>
              <dd>
                {formatDate(booking.serviceStartDate)} – {formatDate(booking.serviceEndDate)}
              </dd>
              {booking.itemType === 'PACKAGE' && booking.snapshotDetails?.route ? (
                <>
                  <dt>Starting flight</dt>
                  <dd>{booking.snapshotDetails.route}
                    {booking.snapshotDetails.flightNumbers ? ` · ${booking.snapshotDetails.flightNumbers}` : ''}
                    {booking.snapshotDetails.flightDepartureAt ? ` · ${booking.snapshotDetails.flightDepartureAt.replace('T', ' ')}` : ''}
                  </dd>
                </>
              ) : null}
              {booking.itemType === 'PACKAGE' && booking.snapshotDetails?.returnRoute ? (
                <>
                  <dt>Return flight</dt>
                  <dd>{booking.snapshotDetails.returnRoute}
                    {booking.snapshotDetails.returnFlightNumbers ? ` · ${booking.snapshotDetails.returnFlightNumbers}` : ''}
                    {booking.snapshotDetails.returnFlightDepartureAt ? ` · ${booking.snapshotDetails.returnFlightDepartureAt.replace('T', ' ')}` : ''}
                  </dd>
                </>
              ) : null}
              {room ? (
                <>
                  <dt>Room</dt>
                  <dd>{room}</dd>
                </>
              ) : null}
              <dt>Travellers</dt>
              <dd>{booking.snapshotDetails?.adultCount != null && booking.snapshotDetails.childCount != null
                ? `${booking.snapshotDetails.adultCount} ${booking.snapshotDetails.adultCount === 1 ? 'adult' : 'adults'} · ${booking.snapshotDetails.childCount} ${booking.snapshotDetails.childCount === 1 ? 'child' : 'children'}`
                : booking.travelerCount}</dd>
              <dt>Created</dt>
              <dd>{formatDate(booking.createdAt.slice(0, 10))}</dd>
              {expiredReason(booking) ? (
                <>
                  <dt>Why it expired</dt>
                  <dd>{expiredReason(booking)}</dd>
                </>
              ) : null}
              {booking.cancelledAt ? (
                <>
                  <dt>Cancelled on</dt>
                  <dd>{formatDate(booking.cancelledAt.slice(0, 10))}</dd>
                </>
              ) : null}
            </dl>
          </section>
          {packageData.data ? (
            <PackageDays pkg={withStartingFlight(packageData.data, startingFlight, returnFlight)} startDate={booking.serviceStartDate} travelers={Math.max(1, booking.travelerCount)} />
          ) : packageId !== null && packageData.loading ? (
            <Skeleton lines={4} height={18} />
          ) : null}
          {booking.itemType === 'PACKAGE' && booking.packageId != null && bookingGroup(booking, openedAt.toISOString().slice(0, 10)) === 'past' ? (
            <section className="booking-review" aria-labelledby="booking-review">
              <h2 id="booking-review" className="booking-rail__title">
                How was the trip?
              </h2>
              <ReviewSection packageId={booking.packageId} subject="package" />
            </section>
          ) : null}
          {booking.status === 'CONFIRMED' || booking.status === 'COMPLETED' ? <BookedPlaces booking={booking} /> : null}
        </div>

        <aside className="hotel-detail__rail">
          <SummaryRail
            title={booking.itemType === 'PACKAGE' ? 'Your package' : 'Your booking'}
            totalValue={<PriceTag amount={booking.totalAmount} currency={booking.currency} />}
            action={
              <div className="booking-actions">
                {isPayable(booking, openedAt) ? (
                  <>
                    <Link className="btn btn--accent btn--block" to={`/checkout/${booking.id}`}>
                      Continue to checkout
                    </Link>
                    <Button variant="secondary" block onClick={() => setCancelOpen(true)}>
                      Cancel booking
                    </Button>
                  </>
                ) : null}
                {review ? (
                  <Link className="btn btn--accent btn--block" to={review}>
                    Write a review
                  </Link>
                ) : null}
                {hotelHref ? (
                  <Link className="btn btn--secondary btn--block" to={hotelHref}>
                    Open the hotel page
                  </Link>
                ) : null}
                {booking.status === 'CONFIRMED' ? (
                  <Button variant="secondary" block onClick={() => setCancelOpen(true)}>
                    Cancel booking
                  </Button>
                ) : null}
              </div>
            }
          >
            <StatusBadge domain="booking" value={booking.status} />
          </SummaryRail>
        </aside>
      </div>

      <CancelBookingDialog
        booking={cancelOpen ? booking : null}
        onClose={closeDialog}
        onDone={afterCancel}
      />
    </>
  )
}
