import { Link, useSearchParams } from 'react-router-dom'
import { listBookings, type Booking } from '../../api/bookings'
import { Button, ErrorMessage, PageHeader, Skeleton, StatusBadge } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { Receipt } from './Receipt'

type Outcome = 'paid' | 'checking' | 'failed' | 'closed'

/** The booking decides; the address only tells apart a failed try from one still being checked. */
function outcomeOf(booking: Booking | undefined, status: string | null): Outcome {
  if (!booking) return 'failed'
  if (booking.status === 'CONFIRMED' || booking.status === 'COMPLETED') return 'paid'
  if (booking.status !== 'PENDING_PAYMENT') return 'closed'
  return status === 'failed' ? 'failed' : 'checking'
}

const TITLES: Record<Outcome, string> = {
  paid: 'Booking confirmed',
  checking: 'Your payment is being checked',
  failed: 'Payment did not go through',
  closed: 'This booking is no longer open',
}

function message(outcome: Outcome, booking: Booking | undefined): string {
  switch (outcome) {
    case 'paid':
      return `Keep reference ${booking?.bookingNumber} if you contact us about this booking.`
    case 'checking':
      return 'We have not had the final answer from the payment provider yet.'
    case 'failed':
      return 'Your booking was not confirmed.'
    case 'closed':
      return `If your card was charged, contact support and quote ${booking?.bookingNumber}.`
  }
}

function heldUntil(instant: string): string {
  return new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' }).format(
    new Date(instant),
  )
}

/** Where the backend sends the traveller after the gateway's callback (WBS-7.2). */
export function PaymentResultPage() {
  const [params] = useSearchParams()
  const bookingNumber = params.get('bookingNumber')
  const { data: bookings, loading, error, reload } = useAsync(listBookings, [bookingNumber])

  if (loading) {
    return (
      <>
        <PageHeader title="Payment" subtitle="Checking your booking…" />
        <Skeleton lines={4} height={18} />
      </>
    )
  }

  if (error || !bookings) {
    return (
      <>
        <PageHeader title="Payment" />
        <ErrorMessage message={error ?? 'Your booking could not be loaded.'} onRetry={reload} />
      </>
    )
  }

  const booking = bookings.find((item) => item.bookingNumber === bookingNumber)
  const outcome = outcomeOf(booking, params.get('status'))
  const stillOpen = booking?.status === 'PENDING_PAYMENT'

  return (
    <div className="receipt-page">
      <div className="receipt-page__head">
        <h1>{TITLES[outcome]}</h1>
        {booking && outcome !== 'paid' ? (
          <StatusBadge domain="booking" value={booking.status} />
        ) : null}
      </div>
      <p>{message(outcome, booking)}</p>

      {booking ? <Receipt booking={booking} paid={outcome === 'paid'} /> : null}
      {booking && stillOpen ? <p>Your price is held until {heldUntil(booking.expiresAt)}.</p> : null}

      <div className="receipt-page__actions">
        {outcome === 'paid' && booking ? (
          <Link className="btn btn--primary" to={`/bookings/${booking.id}`}>
            View booking
          </Link>
        ) : null}
        {outcome === 'checking' ? <Button onClick={reload}>Check again</Button> : null}
        {outcome === 'failed' && booking ? (
          <Link className="btn btn--primary" to={`/checkout/${booking.id}`}>
            Try again
          </Link>
        ) : null}
        <Link className="btn btn--secondary" to="/bookings">
          Go to My bookings
        </Link>
      </div>
    </div>
  )
}
