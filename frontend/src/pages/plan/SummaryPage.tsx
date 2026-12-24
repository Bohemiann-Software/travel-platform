import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { cancelBooking, createBooking, listBookings, type Booking } from '../../api/bookings'
import { startPayments } from '../../api/payments'
import { useAuth } from '../../auth/auth-context'
import { Button, EmptyState, PageHeader, useToast } from '../../components'
import { StopsMap, type Stop } from '../../components/map/StopsMap'
import { airportPlace, countryOfCity } from '../flights/airport-coordinates'
import { SliceLine } from '../flights/FlightRow'
import { money } from '../flights/flight-format'
import { formatDate } from '../bookings/booking-view'
import { readOwnPackage } from './own-package'
import { getPackage, isLocked, newPackageId, partStatus, savePackage } from './saved-packages'
import {
  clearPlan,
  flightBooking,
  hotelBooking,
  readPlan,
  removeFromPlan,
  stayAfter,
  type Plan,
} from './plan-store'

function flightChangeHref(flight: NonNullable<Plan['flight']>): string {
  const first = flight.offer.slices[0]
  const last = flight.offer.slices[flight.offer.slices.length - 1]
  const params = new URLSearchParams({
    origin: first.originCode,
    destination: first.destinationCode,
    departureDate: first.departingAtLocal.slice(0, 10),
    adults: String(flight.travelers),
    plan: 'change',
  })
  if (flight.offer.slices.length > 1) params.set('returnDate', last.departingAtLocal.slice(0, 10))
  return `/flights?${params.toString()}`
}

function hotelChangeHref(choice: NonNullable<Plan['hotel']>): string {
  const params = new URLSearchParams({
    city: choice.hotel.city ?? '',
    checkIn: choice.stay.checkIn,
    checkOut: choice.stay.checkOut,
    adults: String(choice.stay.adults),
    rooms: String(choice.stay.rooms),
    plan: 'change',
  })
  if (choice.hotel.countryCode) params.set('countryCode', choice.hotel.countryCode)
  return `/hotels?${params.toString()}`
}

/** The hotel search that goes with the flight that was chosen. */
function addHotelHref(flight: NonNullable<Plan['flight']>): string {
  const last = flight.offer.slices[0]
  const stay = stayAfter(flight.offer)
  const city = airportPlace(last.destinationCode)?.city ?? last.destinationCode
  const countryCode = countryOfCity(city)
  const params = new URLSearchParams({
    city,
    checkIn: stay.checkIn,
    checkOut: stay.checkOut,
    adults: String(flight.travelers),
    plan: 'both',
    from: 'flight',
  })
  if (countryCode) params.set('countryCode', countryCode)
  return `/hotels?${params.toString()}`
}

function addFlightHref(choice: NonNullable<Plan['hotel']>): string {
  const params = new URLSearchParams({ destination: '', departureDate: choice.stay.checkIn, adults: String(choice.stay.adults), plan: 'change' })
  return `/flights?${params.toString()}`
}

/**
 * The page after the choices: everything that was chosen in one place, with what each costs and the total.
 * Nothing is booked until the traveller presses "Pay now" or "Pay later"; either one makes the bookings,
 * which wait for payment (a flight only while its fare is held) unless they are paid at once.
 */
export function SummaryPage() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()
  const [params] = useSearchParams()
  const userId = user?.id ?? 0
  const { showToast } = useToast()
  const [plan, setPlan] = useState<Plan>(() => readPlan())
  const [busy, setBusy] = useState<'now' | 'later' | null>(null)

  const own = readOwnPackage()
  const packageId = params.get('package') ?? own?.savedId ?? null
  const kept = packageId ? getPackage(userId, packageId) : null
  const [taken, setTaken] = useState<Booking[] | null>(kept ? null : [])

  // the parts of a kept package that are paid or waiting for payment are not booked a second time
  useEffect(() => {
    if (!kept) return
    let cancelled = false
    listBookings()
      .then((all) => !cancelled && setTaken(all))
      .catch(() => !cancelled && setTaken([]))
    return () => {
      cancelled = true
    }
  }, [kept?.id]) // eslint-disable-line react-hooks/exhaustive-deps

  const taken1 = taken ?? []
  const lockedFlight = Boolean(kept?.bookings.flight !== undefined && isLocked(partStatus(taken1.find((b) => b.id === kept?.bookings.flight))))
  const lockedHotel = Boolean(kept?.bookings.hotel !== undefined && isLocked(partStatus(taken1.find((b) => b.id === kept?.bookings.hotel))))
  const flight = lockedFlight ? undefined : plan.flight
  const hotel = lockedHotel ? undefined : plan.hotel
  if (!flight && !hotel) {
    return (
      <>
        <PageHeader title="Your trip" />
        <EmptyState
          title={lockedFlight || lockedHotel ? 'Everything is booked' : 'Nothing chosen yet'}
          description={
            lockedFlight || lockedHotel
              ? 'What you chose is paid or waiting for payment. See it in My packages.'
              : 'Pick a flight, a stay, or both, and they will wait here.'
          }
          action={kept ? <Link to={`/my-packages/${kept.id}`}>Open the package</Link> : <Link to="/search">Start a search</Link>}
        />
      </>
    )
  }

  const currencies = new Set([flight?.offer.currency, hotel?.hotel.offer.currency].filter(Boolean))
  const currency = [...currencies][0] as string
  const total = (flight?.offer.totalAmount ?? 0) + (hotel?.hotel.offer.totalAmount ?? 0)
  const sameCurrency = currencies.size === 1

  const stops: Stop[] = []
  const airport = flight ? airportPlace(flight.offer.slices[0].destinationCode) : null
  if (airport && flight && hotel) {
    stops.push({
      id: 'airport',
      name: `${flight.offer.slices[0].destinationCode} airport`,
      lat: airport.lat,
      lon: airport.lon,
      tone: 'from',
    })
  }
  if (hotel && typeof hotel.hotel.latitude === 'number' && typeof hotel.hotel.longitude === 'number') {
    stops.push({ id: 'hotel', name: hotel.hotel.name, lat: hotel.hotel.latitude, lon: hotel.hotel.longitude, tone: 'to' })
  }

  const makeBookings = async (): Promise<Booking[]> => {
    const made: Booking[] = []
    try {
      if (flight) made.push(await createBooking(flightBooking(flight)))
      if (hotel) made.push(await createBooking(hotelBooking(hotel)))
      return made
    } catch (error) {
      // one without the other would be half a trip: let the first go again
      await Promise.all(made.map((booking) => cancelBooking(booking.id).catch(() => undefined)))
      throw error
    }
  }

  const go = async (mode: 'now' | 'later') => {
    if (!isAuthenticated) {
      navigate(`/login?next=${encodeURIComponent('/summary')}`)
      return
    }
    setBusy(mode)
    try {
      const made = await makeBookings()
      // a package made day by day is kept with the numbers of its bookings, so My packages can show what is paid
      let keptId: string | null = null
      if (own || kept) {
        keptId = kept?.id ?? own?.savedId ?? newPackageId()
        let at = 0
        const bookings = { ...(kept?.bookings ?? {}) }
        if (flight) bookings.flight = made[at++].id
        if (hotel) bookings.hotel = made[at++].id
        savePackage(userId, {
          id: keptId,
          savedAt: '',
          own: { ...(kept?.own ?? own!), savedId: keptId },
          plan,
          bookings,
        })
      }
      clearPlan()
      if (mode === 'later') {
        showToast('Saved. Pay it from My bookings before the time shown there.', 'success')
        navigate(keptId ? `/my-packages/${keptId}` : '/bookings')
        return
      }
      try {
        const { paymentPageUrl } = await startPayments(made.map((booking) => booking.id))
        window.location.assign(paymentPageUrl)
      } catch {
        // the bookings are made and the plan is spent: show them, so they can be paid from there
        showToast('Your booking is saved, but the payment could not be started. Pay it from here.', 'error')
        navigate(keptId ? `/my-packages/${keptId}` : '/bookings')
      }
    } catch (error) {
      showToast(
        error instanceof Error ? error.message : 'It could not be booked. The price may have changed: choose again.',
        'error',
      )
      setBusy(null)
    }
  }

  return (
    <>
      <PageHeader title="Your trip" subtitle="Check what you chose, then pay now or keep it for later." />
      {own ? (
        <p className="summary__add">
          <Link to={own.savedId ? `/my-packages/${own.savedId}` : '/plan'}>Back to the day plan</Link>
        </p>
      ) : null}

      <div className="summary">
        <div className="summary__main">
          {flight ? (
            <section className="summary-card" aria-labelledby="summary-flight">
              <div className="summary-card__head">
                <h2 id="summary-flight">Flight</h2>
                <strong className="summary-card__price">{money(flight.offer.totalAmount, flight.offer.currency, 2)}</strong>
              </div>
              <p className="summary-card__line">
                {flight.offer.airlineName} · {flight.travelers} traveller{flight.travelers === 1 ? '' : 's'}
              </p>
              <div className="summary-card__slices">
                {flight.offer.slices.map((slice, index) => (
                  <SliceLine key={index} slice={slice} showDay={flight.offer.slices.length > 1} />
                ))}
              </div>
              <div className="summary-card__actions">
                <Link to={flightChangeHref(flight)} className="btn btn--secondary btn--sm">
                  Change flight
                </Link>
                <button type="button" className="btn btn--secondary btn--sm" onClick={() => setPlan(removeFromPlan('flight'))}>
                  Remove
                </button>
              </div>
            </section>
          ) : hotel ? (
            <p className="summary__add">
              Need a flight too? <Link to={addFlightHref(hotel)}>Add a flight</Link>
            </p>
          ) : null}

          {hotel ? (
            <section className="summary-card" aria-labelledby="summary-hotel">
              <div className="summary-card__head">
                <h2 id="summary-hotel">Stay</h2>
                <strong className="summary-card__price">
                  {money(hotel.hotel.offer.totalAmount, hotel.hotel.offer.currency, 2)}
                </strong>
              </div>
              <p className="summary-card__line">
                <strong>{hotel.hotel.name}</strong>
                {hotel.hotel.stars ? ` · ${hotel.hotel.stars} stars` : ''}
              </p>
              <p className="summary-card__line">{[hotel.hotel.address, hotel.hotel.city].filter(Boolean).join(' · ')}</p>
              <p className="summary-card__line">
                {formatDate(hotel.stay.checkIn)} – {formatDate(hotel.stay.checkOut)} · {hotel.hotel.offer.roomName} ·{' '}
                {money(hotel.hotel.offer.nightlyAmount, hotel.hotel.offer.currency, 2)} per night
                {hotel.hotel.offer.refundable ? ' · free cancellation' : ''}
              </p>
              <div className="summary-card__actions">
                <Link to={hotelChangeHref(hotel)} className="btn btn--secondary btn--sm">
                  Change stay
                </Link>
                <button type="button" className="btn btn--secondary btn--sm" onClick={() => setPlan(removeFromPlan('hotel'))}>
                  Remove
                </button>
              </div>
            </section>
          ) : flight ? (
            <p className="summary__add">
              Need a place to stay? <Link to={addHotelHref(flight)}>Add a hotel</Link>
            </p>
          ) : null}

          {stops.length > 0 ? (
            <StopsMap
              stops={stops}
              description={stops.length > 1 ? 'Map with the airport and the stay' : 'Map with the stay'}
              height={300}
            />
          ) : null}
        </div>

        <aside className="summary-pay" aria-label="Payment">
          <h2>Total</h2>
          <p className="summary-pay__total">{sameCurrency ? money(total, currency, 2) : 'Mixed currencies'}</p>
          <Button block disabled={busy !== null || !sameCurrency || taken === null} onClick={() => void go('now')}>
            {busy === 'now' ? 'Booking…' : 'Pay now'}
          </Button>
          <Button block variant="secondary" disabled={busy !== null || !sameCurrency || taken === null} onClick={() => void go('later')}>
            {busy === 'later' ? 'Saving…' : 'Pay later'}
          </Button>
          {flight && hotel ? (
            <p className="summary-pay__note">The flight and the stay are paid together, in one payment.</p>
          ) : null}
          <p className="summary-pay__note">
            Pay later keeps your booking in My bookings until the time shown there: a flight only as long as its
            fare is held, a stay up to 24 hours. If it is not paid by then, or the flight or stay is gone, it expires.
          </p>
        </aside>
      </div>
    </>
  )
}
