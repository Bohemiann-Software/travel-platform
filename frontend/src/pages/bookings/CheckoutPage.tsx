import { useState } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { getBooking, type Booking } from '../../api/bookings'
import { isPaymentProfileComplete } from '../../api/types'
import { useAuth } from '../../auth/auth-context'
import {
  Badge,
  Button,
  Card,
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

const STEPS = ['Choose room', 'Review details', 'Pay securely', 'Confirmed']

/** The hotel page of this booking, with the same stay; the search when that is unknown. */
function hotelLink(booking: Booking): string {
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
 * Checkout summary (design flow screen 11, WBS-6.2). The booking already exists
 * when this page opens. Paying it arrives with WBS-7.2.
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

  const hotelName = booking.snapshotDetails?.hotelName
  const title = hotelName ? `Book ${hotelName}` : 'Complete your booking'

  if (!isPayable(booking, openedAt)) {
    return (
      <>
        <PageHeader title={title} />
        <h2>This price hold has expired</h2>
        <p>Room prices change, so please search again to get a current offer.</p>
        <p>
          <Link to="/hotels">Search stays again</Link>
        </p>
      </>
    )
  }

  const stay = bookingSubtitle(booking)
  const billingComplete = isPaymentProfileComplete(user)

  return (
    <>
      <PageHeader title={title} />
      <Steps steps={STEPS} current={1} />

      <div className="hotel-detail">
        <div className="hotel-detail__main">
          <section aria-labelledby="staying">
            <h2 id="staying">Who is staying</h2>
            <p>
              {user?.firstName} {user?.lastName}
            </p>
            <p>{user?.email}</p>
            {user?.phoneNumber ? <p>{user.phoneNumber}</p> : null}
          </section>

          <section aria-labelledby="billing-details" style={{ marginTop: 'var(--space-6)' }}>
            <h2 id="billing-details">Billing details for payment</h2>
            {user && (!billingComplete || editingBilling) ? (
              <Card
                header={
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
                    <span>
                      {billingComplete
                        ? 'Update your billing details'
                        : 'Complete your billing details to continue'}
                    </span>
                    <Badge tone={billingComplete ? 'success' : 'warning'}>
                      {billingComplete ? 'Complete' : 'Required for iyzico'}
                    </Badge>
                  </div>
                }
              >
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
              </Card>
            ) : user ? (
              <Card>
                <p>
                  <strong>ID number:</strong> {user.identityNumber}
                </p>
                <p>
                  <strong>Address:</strong> {user.address}, {user.city}, {user.country}
                </p>
                <Button variant="secondary" size="sm" onClick={() => setEditingBilling(true)}>
                  Edit billing details
                </Button>
              </Card>
            ) : null}
          </section>

          <section aria-labelledby="payment" style={{ marginTop: 'var(--space-6)' }}>
            <h2 id="payment">How payment works</h2>
            <p>
              You pay on the payment gateway’s own secure page. We never see or store your card.
              When the gateway confirms, your booking turns Confirmed.
            </p>
          </section>
        </div>

        <aside className="hotel-detail__rail">
          <SummaryRail
            title="Your booking"
            totalLabel="To pay"
            totalValue={<PriceTag amount={booking.totalAmount} currency={booking.currency} />}
            note={`Price held until ${formatTime(booking.expiresAt)}. This price is saved with your booking.`}
            action={
              <>
                <Button block disabled>
                  Continue to secure payment
                </Button>
                <p className="field__hint">Payment is not available yet</p>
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
                  <Link to={hotelLink(booking)}>Change room or dates</Link>
                </p>
              </>
            }
          >
            <p className="booking-rail__chosen">
              <b>{hotelName ?? booking.bookingNumber}</b>
              {booking.snapshotDetails?.city ? `, ${booking.snapshotDetails.city}` : ''}
            </p>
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
