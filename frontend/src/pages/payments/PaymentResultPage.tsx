import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { startPayment } from '../../api/payments'
import { clearPayChain, readPayChain, rememberPayChain } from '../trips/trip-booking'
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
  const [nextError, setNextError] = useState<string | null>(null)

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

  // a trip with a flight and a stay is paid one after the other: when this one is paid, the next is offered
  // the chain may be left over from a trip the traveller never finished paying: it only counts
  // when the booking paid now is one of its parts
  const stored = readPayChain()
  const chain = booking && stored?.bookingIds.includes(booking.id) ? stored : null
  const next =
    outcome === 'paid' && booking && chain
      ? bookings.find((item) => chain.bookingIds.includes(item.id) && item.id !== booking.id && item.status === 'PENDING_PAYMENT')
      : undefined
  if (outcome === 'paid' && chain && !next) clearPayChain()
  const payNext = async () => {
    if (!next || !chain) return
    setNextError(null)
    try {
      rememberPayChain(chain.tripId, chain.bookingIds.filter((id) => id !== booking?.id))
      const { paymentPageUrl } = await startPayment(next.id)
      window.location.assign(paymentPageUrl)
    } catch (failure) {
      setNextError(failure instanceof Error ? failure.message : 'The next payment could not be started.')
    }
  }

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

      {next ? (
        <p className="receipt-page__next">
          Your trip has one more part to pay: <strong>{next.snapshotDetails?.hotelName ?? next.snapshotDetails?.flightName ?? 'the next booking'}</strong> ({next.totalAmount} {next.currency}).
        </p>
      ) : null}
      {nextError ? <p role="alert">{nextError}</p> : null}

      <div className="receipt-page__actions">
        {next ? <Button onClick={() => void payNext()}>Pay the next one</Button> : null}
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
