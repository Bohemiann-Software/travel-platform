import { useEffect, useState } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { getBooking, type Booking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import { startPayment } from '../../api/payments'
import { isPaymentProfileComplete } from '../../api/types'
import { useAuth } from '../../auth/auth-context'
import {
  Badge,
  Button,
  ErrorMessage,
  PageHeader,
  PriceTag,
  Skeleton,
  Steps,
  SummaryRail,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { ProfileForm } from '../ProfileForm'
import { bookingSubtitle, formatDate, isPayable } from './booking-view'

const HOTEL_STEPS = ['Choose room', 'Review details', 'Pay securely', 'Confirmed']
const STEP_NOTES = ['', '', 'Gateway page', 'Receipt']

/** The page for the booked item, preserving hotel dates when available. */
function bookedItemLink(booking: Booking): string {
  if (booking.itemType === 'PACKAGE') {
    return booking.packageId ? `/packages/${booking.packageId}` : '/packages'
  }
  const { source, externalId, rooms = 1 } = booking.snapshotDetails ?? {}
  if (!source || !externalId) return '/hotels'
  const stay = `checkIn=${booking.serviceStartDate}&checkOut=${booking.serviceEndDate}&adults=${booking.travelerCount}&rooms=${rooms}&currency=${booking.currency}`
  return `/hotels/${encodeURIComponent(source)}/${encodeURIComponent(externalId)}?${stay}`
}

function formatTime(instant: string): string {
  return new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' }).format(
    new Date(instant),
  )
}

/**
 * Checkout summary (design flow screen 11, WBS-6.2 and 7.2). The booking already exists
 * when this page opens; paying it happens on the gateway's own page.
 */
export function CheckoutPage() {
  const bookingId = Number(useParams().bookingId)
  const { user } = useAuth()
  const { data: booking, loading, error, reload } = useAsync(
    () => getBooking(bookingId),
    [bookingId],
  )
  // read once, so that rendering stays pure
  const [openedAt] = useState(() => new Date())
  const [editingBilling, setEditingBilling] = useState(false)
  const [paying, setPaying] = useState(false)
  const [payError, setPayError] = useState<string | null>(null)

  // coming back with the browser's Back button can restore this page as it was left
  useEffect(() => {
    const restored = (event: PageTransitionEvent) => {
      if (event.persisted) setPaying(false)
    }
    window.addEventListener('pageshow', restored)
    return () => window.removeEventListener('pageshow', restored)
  }, [])

  async function pay() {
    setPaying(true)
    setPayError(null)
    try {
      const { paymentPageUrl } = await startPayment(bookingId)
      window.location.assign(paymentPageUrl)
    } catch (cause) {
      setPayError(cause instanceof ApiError ? cause.message : 'The payment could not be started.')
      setPaying(false)
    }
  }

  if (loading) {
    return (
      <>
        <PageHeader title="Checkout" subtitle="Loading your booking…" />
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  if (error || !booking) {
    return (
      <>
        <PageHeader title="Checkout" />
        <ErrorMessage message={error ?? 'The booking could not be loaded.'} onRetry={reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to="/bookings">My bookings</Link>
        </p>
      </>
    )
  }

  if (booking.status !== 'PENDING_PAYMENT') {
    return <Navigate to={`/bookings/${booking.id}`} replace />
  }

  const packageBooking = booking.itemType === 'PACKAGE'
  const itemName = packageBooking
    ? booking.snapshotDetails?.packageTitle
    : booking.snapshotDetails?.hotelName
  const title = itemName ? `Book ${itemName}` : 'Complete your booking'

  if (!isPayable(booking, openedAt)) {
    return (
      <>
        <PageHeader title={title} />
        <h2>This price hold has expired</h2>
        <p>
          {packageBooking
            ? 'This departure may no longer be available. Choose a package departure again to continue.'
            : 'Room prices change, so please search again to get a current offer.'}
        </p>
        <p>
          <Link to={packageBooking ? bookedItemLink(booking) : '/hotels'}>
            {packageBooking ? 'Choose a package departure' : 'Search stays again'}
          </Link>
        </p>
      </>
    )
  }

  const stay = bookingSubtitle(booking)
  const billingComplete = isPaymentProfileComplete(user)
  const steps = packageBooking
    ? ['Choose package', 'Review details', 'Pay securely', 'Confirmed']
    : HOTEL_STEPS

  return (
    <>
      <PageHeader title={title} />
      <Steps steps={steps} current={1} notes={STEP_NOTES} />

      <div className="hotel-detail">
        <div className="hotel-detail__main">
          <section className="booking-rail" aria-labelledby="staying">
            <h2 id="staying" className="booking-rail__title">
              {packageBooking ? 'Who is travelling' : 'Who is staying'}
            </h2>
            <dl className="detail-grid">
              <div>
                <dt>Full name</dt>
                <dd>
                  {user?.firstName} {user?.lastName}
                </dd>
              </div>
              <div>
                <dt>Email for confirmation</dt>
                <dd>{user?.email}</dd>
              </div>
              {user?.phoneNumber ? (
                <div>
                  <dt>Phone</dt>
                  <dd>{user.phoneNumber}</dd>
                </div>
              ) : null}
            </dl>
          </section>

          <section
            className="booking-rail"
            aria-labelledby="billing-details"
            style={{ marginTop: 'var(--space-4)' }}
          >
            <div className="box-head">
              <h2 id="billing-details" className="booking-rail__title">
                Billing details for payment
              </h2>
              {user && billingComplete && !editingBilling ? (
                <Button variant="secondary" size="sm" onClick={() => setEditingBilling(true)}>
                  Edit billing details
                </Button>
              ) : null}
            </div>
            {user && (!billingComplete || editingBilling) ? (
              <>
                <div className="box-head">
                  <strong>
                    {billingComplete
                      ? 'Update your billing details'
                      : 'Complete your billing details to continue'}
                  </strong>
                  <Badge tone={billingComplete ? 'success' : 'warning'}>
                    {billingComplete ? 'Complete' : 'Required for iyzico'}
                  </Badge>
                </div>
                <p className="field__hint">
                  iyzico Checkout Form requires your phone number, identity number, address, city,
                  and country. Saving here updates your profile without losing your price hold.
                </p>
                <ProfileForm
                  key={user.id}
                  user={user}
                  requireBillingFields
                  idPrefix="checkout-billing"
                  submitLabel="Save billing details"
                  onSaved={() => setEditingBilling(false)}
                />
                {editingBilling ? (
                  <p style={{ marginTop: 'var(--space-3)', marginBottom: 0 }}>
                    <Button variant="ghost" size="sm" onClick={() => setEditingBilling(false)}>
                      Cancel
                    </Button>
                  </p>
                ) : null}
              </>
            ) : user ? (
              <dl className="detail-grid">
                <div>
                  <dt>ID number</dt>
                  <dd>{user.identityNumber}</dd>
                </div>
                <div>
                  <dt>Address</dt>
                  <dd>
                    {user.address}, {user.city}, {user.country}
                  </dd>
                </div>
              </dl>
            ) : null}
          </section>
        </div>

        <aside className="hotel-detail__rail">
          <SummaryRail
            title={packageBooking ? 'Your package' : 'Your booking'}
            totalLabel="To pay"
            totalValue={<PriceTag amount={booking.totalAmount} currency={booking.currency} />}
            note={`Price held until ${formatTime(booking.expiresAt)}. This price is saved with your booking.`}
            action={
              <>
                <Button variant="accent" block disabled={!billingComplete} loading={paying} onClick={pay}>
                  Continue to secure payment
                </Button>
                {payError ? <ErrorMessage message={payError} /> : null}
                {!billingComplete ? (
                  <p className="field__hint">
                    Complete your billing details above or in{' '}
                    <Link to={`/profile?next=${encodeURIComponent(`/checkout/${booking.id}`)}`}>
                      My profile
                    </Link>
                    .
                  </p>
                ) : null}
                <p>
                  <Link to={bookedItemLink(booking)}>
                    {packageBooking ? 'Change package or departure' : 'Change room or dates'}
                  </Link>
                </p>
              </>
            }
          >
            <p className="booking-rail__chosen">
              <b>{itemName ?? booking.bookingNumber}</b>
              {booking.snapshotDetails?.city ? `, ${booking.snapshotDetails.city}` : ''}
            </p>
            {packageBooking && booking.snapshotDetails?.route ? (
              <p className="booking-rail__chosen">
                Starting flight · {booking.snapshotDetails.route}
                {booking.snapshotDetails.flightNumbers ? ` · ${booking.snapshotDetails.flightNumbers}` : ''}
                {booking.snapshotDetails.flightDepartureAt ? ` · ${booking.snapshotDetails.flightDepartureAt.replace('T', ' ')}` : ''}
              </p>
            ) : null}
            {stay ? <p className="booking-rail__chosen">{stay}</p> : null}
            <p className="booking-rail__chosen">
              {formatDate(booking.serviceStartDate)} – {formatDate(booking.serviceEndDate)} ·{' '}
              {booking.travelerCount} traveller{booking.travelerCount === 1 ? '' : 's'}
            </p>
          </SummaryRail>
        </aside>
      </div>
    </>
  )
}
