import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { startPayment } from '../../api/payments'
import { updateTrip, type TripResponse } from '../../api/trips'
import { Badge, Button, DateInput, FormField, Input, useToast, type BadgeTone } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { formatDate } from '../bookings/booking-view'
import {
  PART_STATE_LABELS,
  amountDue,
  confirmParts,
  hasBookedParts,
  loadBookings,
  rememberPayChain,
  removePart,
  replaceParam,
  tripParts,
  type PartState,
  type TripPart,
} from './trip-booking'

const TONES: Record<PartState, BadgeTone> = {
  planned: 'muted',
  pending: 'warning',
  paid: 'success',
  expired: 'danger',
  cancelled: 'muted',
}

function money(amount: number, currency: string): string {
  return new Intl.NumberFormat('en-GB', { style: 'currency', currency, maximumFractionDigits: 2 }).format(amount)
}

/** The address of the search that replaces a part: the same route or city, in the same trip. */
function changeHref(trip: TripResponse, part: TripPart): string {
  const draft = part.draft
  const replace = replaceParam(part)
  if (part.kind === 'HOTEL') {
    const params = new URLSearchParams({
      city: draft?.snapshotDetails.city ?? trip.destination,
      checkIn: draft?.serviceStartDate ?? trip.startDate,
      checkOut: draft?.serviceEndDate ?? trip.endDate,
      adults: String(draft?.travelerCount ?? 2),
      tripId: String(trip.id),
      replace,
    })
    return `/hotels?${params.toString()}`
  }
  const [origin = '', destination = ''] = (draft?.snapshotDetails.route ?? '').split(' → ')
  const params = new URLSearchParams({
    origin,
    destination,
    departureDate: draft?.serviceStartDate ?? trip.startDate,
    adults: String(draft?.travelerCount ?? 1),
    tripId: String(trip.id),
    replace,
  })
  if (draft && draft.serviceEndDate !== draft.serviceStartDate) params.set('returnDate', draft.serviceEndDate)
  return `/flights?${params.toString()}`
}

function EditTripForm({ trip, onDone }: { trip: TripResponse; onDone: () => void }) {
  const { showToast } = useToast()
  const [title, setTitle] = useState(trip.title)
  const [destination, setDestination] = useState(trip.destination)
  const [startDate, setStartDate] = useState(trip.startDate)
  const [endDate, setEndDate] = useState(trip.endDate)
  const [saving, setSaving] = useState(false)

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (endDate < startDate) {
      showToast('The end of the trip cannot be before its start.', 'error')
      return
    }
    setSaving(true)
    try {
      await updateTrip(trip.id, { title: title.trim(), destination: destination.trim(), startDate, endDate })
      showToast('Trip updated.', 'success')
      onDone()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The trip could not be updated.', 'error')
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="trip-edit" onSubmit={(event) => void submit(event)} aria-label="Edit trip">
      <FormField id="trip-edit-title" label="Trip name" required>
        <Input id="trip-edit-title" value={title} onChange={(event) => setTitle(event.target.value)} required />
      </FormField>
      <FormField id="trip-edit-destination" label="Destination" required>
        <Input
          id="trip-edit-destination"
          value={destination}
          onChange={(event) => setDestination(event.target.value)}
          required
        />
      </FormField>
      <FormField id="trip-edit-start" label="From" required>
        <DateInput id="trip-edit-start" value={startDate} onChange={(event) => setStartDate(event.target.value)} required />
      </FormField>
      <FormField id="trip-edit-end" label="To" required>
        <DateInput id="trip-edit-end" value={endDate} onChange={(event) => setEndDate(event.target.value)} required />
      </FormField>
      <div className="trip-edit__actions">
        <Button type="submit" size="sm" disabled={saving}>
          {saving ? 'Saving…' : 'Save changes'}
        </Button>
        <Button type="button" variant="secondary" size="sm" onClick={onDone}>
          Cancel
        </Button>
      </div>
    </form>
  )
}

/**
 * The flights and stays of a trip as one summary: what each is, where it stands (not confirmed, pending payment,
 * paid, expired), what it costs together, and what can be done: confirm (which makes the bookings), pay the total,
 * change or remove a part, edit the trip itself.
 */
export function TripSummary({ trip, onChanged }: { trip: TripResponse; onChanged: () => void }) {
  const navigate = useNavigate()
  const { showToast } = useToast()
  const bookings = useAsync(
    loadBookings,
    [trip.id, JSON.stringify(trip.days.map((day) => day.items.map((item) => item.bookingId)))],
    { enabled: hasBookedParts(trip) },
  )
  const [busy, setBusy] = useState(false)
  const [editing, setEditing] = useState(false)

  const parts = tripParts(trip, bookings.data ?? [])
  const due = amountDue(parts)
  const toConfirm = parts.filter((part) => part.draft && (part.state === 'planned' || part.state === 'expired'))
  const pending = parts.filter((part) => part.state === 'pending' && part.booking)

  if (parts.length === 0 && !editing) {
    return (
      <section className="trip-summary" aria-labelledby="trip-summary-title">
        <div className="trip-summary__head">
          <h2 id="trip-summary-title">Flights and stays</h2>
          <Button variant="secondary" size="sm" onClick={() => setEditing(true)}>
            Edit trip
          </Button>
        </div>
        <p className="trip-summary__empty">
          Nothing to book yet. Choose a <Link to="/flights">flight</Link> or a <Link to="/hotels">stay</Link> and add
          it to this trip.
        </p>
      </section>
    )
  }

  const confirm = async () => {
    setBusy(true)
    try {
      await confirmParts(trip, toConfirm)
      showToast('Confirmed. Your bookings wait for payment in Bookings.', 'success')
      navigate('/bookings')
    } catch (error) {
      showToast(
        error instanceof Error ? error.message : 'It could not be confirmed. The price may have changed: choose again.',
        'error',
      )
      onChanged()
    } finally {
      setBusy(false)
    }
  }

  const payTotal = async () => {
    const ids = pending.map((part) => (part.booking as NonNullable<typeof part.booking>).id)
    setBusy(true)
    try {
      rememberPayChain(trip.id, ids)
      const { paymentPageUrl } = await startPayment(ids[0])
      window.location.assign(paymentPageUrl)
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The payment could not be started.', 'error')
      setBusy(false)
    }
  }

  const remove = async (part: TripPart) => {
    setBusy(true)
    try {
      await removePart(trip, part)
      showToast(`${part.kind === 'FLIGHT' ? 'Flight' : 'Stay'} removed from this trip.`, 'success')
      onChanged()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'It could not be removed.', 'error')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="trip-summary" aria-labelledby="trip-summary-title">
      <div className="trip-summary__head">
        <h2 id="trip-summary-title">Flights and stays</h2>
        <Button variant="secondary" size="sm" onClick={() => setEditing((open) => !open)} aria-expanded={editing}>
          {editing ? 'Close' : 'Edit trip'}
        </Button>
      </div>

      {editing ? <EditTripForm trip={trip} onDone={() => { setEditing(false); onChanged() }} /> : null}

      <ul className="trip-summary__parts">
        {parts.map((part) => (
          <li key={part.item.id} className={`trip-part trip-part--${part.state}`}>
            <div className="trip-part__kind" aria-hidden="true">
              {part.kind === 'FLIGHT' ? 'Flight' : 'Stay'}
            </div>
            <div className="trip-part__body">
              <h3>{part.booking?.snapshotDetails?.flightName ?? part.item.title ?? (part.kind === 'FLIGHT' ? 'Flight' : 'Stay')}</h3>
              <p className="trip-part__notes">{part.item.notes}</p>
              {part.booking ? (
                <p className="trip-part__due">
                  {part.state === 'pending'
                    ? `Pay before ${new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(part.booking.expiresAt))}`
                    : part.state === 'expired'
                      ? 'The time to pay ran out. Confirm again to book it anew.'
                      : `Booking ${part.booking.bookingNumber} · ${formatDate(part.booking.serviceStartDate)}`}
                </p>
              ) : null}
            </div>
            <div className="trip-part__side">
              <Badge tone={TONES[part.state]}>{PART_STATE_LABELS[part.state]}</Badge>
              {part.amount !== null && part.currency ? (
                <strong className="trip-part__price">{money(part.amount, part.currency)}</strong>
              ) : null}
              {part.state !== 'paid' ? (
                <div className="trip-part__actions">
                  <Link to={changeHref(trip, part)} className="btn btn--secondary btn--sm">
                    Change
                  </Link>
                  <button type="button" className="btn btn--secondary btn--sm" disabled={busy} onClick={() => void remove(part)}>
                    Remove
                  </button>
                </div>
              ) : null}
            </div>
          </li>
        ))}
      </ul>

      <div className="trip-summary__total">
        <div>
          {due ? (
            <>
              <span>{parts.length > 1 ? 'Total to pay' : 'To pay'}</span>
              <strong>{money(due.amount, due.currency)}</strong>
            </>
          ) : (
            <span>Everything is paid or closed.</span>
          )}
        </div>
        <div className="trip-summary__buttons">
          {toConfirm.length > 0 ? (
            <Button disabled={busy} onClick={() => void confirm()}>
              {busy ? 'Confirming…' : 'Confirm and go to Bookings'}
            </Button>
          ) : null}
          {pending.length > 0 && toConfirm.length === 0 ? (
            <Button disabled={busy} onClick={() => void payTotal()}>
              Pay {money(pending.reduce((sum, part) => sum + (part.amount ?? 0), 0), pending[0].currency ?? 'EUR')} now
            </Button>
          ) : null}
          {parts.some((part) => part.booking) ? (
            <Link to="/bookings" className="btn btn--secondary">
              Bookings
            </Link>
          ) : null}
        </div>
      </div>
    </section>
  )
}
