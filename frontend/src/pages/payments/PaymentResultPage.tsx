import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { startPayments } from '../../api/payments'
import { listBookings, type Booking } from '../../api/bookings'
import { Button, ErrorMessage, PageHeader, Skeleton, StatusBadge } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { Receipt } from './Receipt'

type Outcome = 'paid' | 'checking' | 'failed' | 'closed' | 'partly'

/** The booking decides; the address only tells apart a failed try from one still being checked. */
function outcomeOf(booking: Booking, status: string | null): Outcome {
  if (booking.status === 'CONFIRMED' || booking.status === 'COMPLETED') return 'paid'
  if (booking.status !== 'PENDING_PAYMENT') return 'closed'
  return status === 'failed' ? 'failed' : 'checking'
}

/** One payment can cover a flight and a stay, so the page answers for all of them together. */
function overallOutcome(bookings: Booking[], status: string | null): Outcome {
  if (bookings.length === 0) return 'failed'
  const outcomes = bookings.map((booking) => outcomeOf(booking, status))
  if (outcomes.every((outcome) => outcome === outcomes[0])) return outcomes[0]
  if (outcomes.includes('checking')) return 'checking'
  if (outcomes.includes('paid')) return 'partly'
  return outcomes.includes('failed') ? 'failed' : 'closed'
}

const TITLES: Record<Outcome, string> = {
  paid: 'Booking confirmed',
  checking: 'Your payment is being checked',
  failed: 'Payment did not go through',
  closed: 'This booking is no longer open',
  partly: 'Only part of your booking is confirmed',
}

const references = (bookings: Booking[]) => bookings.map((booking) => booking.bookingNumber).join(' and ')

function message(outcome: Outcome, bookings: Booking[]): string {
  switch (outcome) {
    case 'paid':
      return `Keep reference ${references(bookings)} if you contact us about this booking.`
    case 'checking':
      return 'We have not had the final answer from the payment provider yet.'
    case 'failed':
      return 'Your booking was not confirmed.'
    case 'closed':
      return `If your card was charged, contact support and quote ${references(bookings)}.`
    case 'partly': {
      const lost = bookings.filter((booking) => outcomeOf(booking, null) !== 'paid')
      return `${references(lost)} could not be confirmed. What you paid for it is refunded to your card.`
    }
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
  const [retryError, setRetryError] = useState<string | null>(null)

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

  const paidFor = (bookingNumber?.split(',') ?? [])
    .map((number) => bookings.find((item) => item.bookingNumber === number))
    .filter((item): item is Booking => item !== undefined)
  const outcome = overallOutcome(paidFor, params.get('status'))
  const single = paidFor.length === 1 ? paidFor[0] : undefined
  const open = paidFor.filter((item) => item.status === 'PENDING_PAYMENT')

  const tryTogether = async () => {
    setRetryError(null)
    try {
      const { paymentPageUrl } = await startPayments(open.map((item) => item.id))
      window.location.assign(paymentPageUrl)
    } catch (failure) {
      setRetryError(failure instanceof Error ? failure.message : 'The payment could not be started.')
    }
  }

  return (
    <div className="receipt-page">
      <div className="receipt-page__head">
        <h1>{TITLES[outcome]}</h1>
        {single && outcome !== 'paid' ? <StatusBadge domain="booking" value={single.status} /> : null}
      </div>
      <p>{message(outcome, paidFor)}</p>

      {paidFor.map((item) => (
        <Receipt key={item.id} booking={item} paid={outcomeOf(item, null) === 'paid'} />
      ))}
      {open.length > 0 ? <p>Your price is held until {heldUntil(open[0].expiresAt)}.</p> : null}
      {retryError ? <p role="alert">{retryError}</p> : null}

      <div className="receipt-page__actions">
        {outcome === 'paid' && single ? (
          <Link className="btn btn--primary" to={`/bookings/${single.id}`}>
            View booking
          </Link>
        ) : null}
        {outcome === 'checking' ? <Button onClick={reload}>Check again</Button> : null}
        {outcome === 'failed' && single ? (
          <Link className="btn btn--primary" to={`/checkout/${single.id}`}>
            Try again
          </Link>
        ) : null}
        {outcome === 'failed' && paidFor.length > 1 ? (
          <Button onClick={() => void tryTogether()}>Try again</Button>
        ) : null}
        <Link className="btn btn--secondary" to="/bookings">
          Go to My bookings
        </Link>
      </div>
    </div>
  )
}
