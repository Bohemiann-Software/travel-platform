import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { cancelBooking, listBookings, type Booking } from '../../api/bookings'
import { useAuth } from '../../auth/auth-context'
import { EmptyState, useToast } from '../../components'
import { money } from '../flights/flight-format'
import { expiredReason } from '../bookings/booking-view'
import { writeOwnPackage } from './own-package'
import { PartStatusChip } from './PartStatusChip'
import { PlannerPage } from './PlannerPage'
import { PlacesMap } from '../bookings/BookedPlaces'
import type { BookedPlace } from '../bookings/booking-places'
import { airportPlace } from '../flights/airport-coordinates'
import { writePlan } from './plan-store'
import { getPackage, isLocked, partStatus, type SavedPackage } from './saved-packages'

/**
 * A kept package: the planner as it was left, and under it what has been paid. A flight or a stay that waits for
 * payment or is paid cannot be changed here (cancel the booking first); the things to do can always be moved.
 */
export function SavedPackagePage() {
  const { packageId = '' } = useParams()
  return <SavedPackageView key={packageId} packageId={packageId} />
}

function SavedPackageView({ packageId }: { packageId: string }) {
  const { user } = useAuth()
  const { showToast } = useToast()
  const userId = user?.id ?? 0
  const [item] = useState<SavedPackage | null>(() => {
    const found = getPackage(userId, packageId)
    if (found) {
      // the planner reads the browser store: hand it the package as it was kept
      writeOwnPackage({ ...found.own, savedId: found.id })
      writePlan(found.plan)
    }
    return found
  })
  const [bookings, setBookings] = useState<Booking[]>([])
  const [reloads, setReloads] = useState(0)

  useEffect(() => {
    let cancelled = false
    listBookings()
      .then((all) => {
        if (!cancelled) setBookings(all)
      })
      .catch(() => undefined)
    return () => {
      cancelled = true
    }
  }, [reloads])

  if (item === null) {
    return <EmptyState title="Package not found" description="It may have been deleted." action={<Link to="/my-packages">My packages</Link>} />
  }

  const byId = new Map(bookings.map((booking) => [booking.id, booking]))
  const flightBooking = item.bookings.flight === undefined ? undefined : byId.get(item.bookings.flight)
  const hotelBooking = item.bookings.hotel === undefined ? undefined : byId.get(item.bookings.hotel)
  const locked = {
    flight: isLocked(partStatus(flightBooking)),
    hotel: isLocked(partStatus(hotelBooking)),
  }

  const cancel = async (booking: Booking) => {
    if (!window.confirm('Cancel this booking? You can choose and book it again afterwards.')) return
    try {
      await cancelBooking(booking.id)
      showToast('The booking is cancelled.', 'success')
      setReloads((count) => count + 1)
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'It could not be cancelled.', 'error')
    }
  }

  // the airport and the stay together, so the way between them can be opened
  const places: BookedPlace[] = []
  const offer = item.plan.flight?.offer
  if (offer) {
    const landing = offer.slices[0]?.destinationCode
    const spot = landing ? airportPlace(landing) : null
    if (landing && spot) places.push({ id: `airport-${landing}`, name: `${spot.city} airport (${landing})`, lat: spot.lat, lon: spot.lon, tone: 'airport', note: 'Lands here' })
  }
  const stay = item.plan.hotel?.hotel
  if (stay && typeof stay.latitude === 'number' && typeof stay.longitude === 'number') {
    places.push({ id: 'hotel', name: stay.name, lat: stay.latitude, lon: stay.longitude, tone: 'hotel', note: stay.address ?? undefined })
  }

  const rows = [
    { name: 'Flight', chosen: Boolean(item.plan.flight), booking: flightBooking, amount: item.plan.flight?.offer.totalAmount, currency: item.plan.flight?.offer.currency },
    { name: 'Stay', chosen: Boolean(item.plan.hotel), booking: hotelBooking, amount: item.plan.hotel?.hotel.offer.totalAmount, currency: item.plan.hotel?.hotel.offer.currency },
  ].filter((row) => row.chosen)

  return (
    <>
      <p className="my-packages__back">
        <Link to="/my-packages">← My packages</Link>
      </p>
      <PlannerPage key={`${item.id}-${locked.flight}-${locked.hotel}`} locked={locked} />

      {places.length === 2 ? <PlacesMap places={places} title="Airport and stay" /> : null}

      <section className="pkg-payments" aria-labelledby="pkg-payments">
        <h2 id="pkg-payments">Payments</h2>
        {rows.length === 0 ? <p>This package has no flight or stay yet, so there is nothing to pay.</p> : null}
        <ul>
          {rows.map((row) => {
            const status = partStatus(row.booking)
            return (
              <li key={row.name} className={`pkg-pay pkg-pay--${status}`}>
                <div>
                  <strong>{row.name}</strong>
                  {row.amount !== undefined && row.currency ? <span> · {money(row.amount, row.currency, 2)}</span> : null}
                  {row.booking ? <span className="pkg-pay__ref"> · {row.booking.bookingNumber}</span> : null}
                  {row.booking && expiredReason(row.booking) ? <small>{expiredReason(row.booking)}</small> : null}
                </div>
                <PartStatusChip status={status} />
                <div className="summary-card__actions">
                  {row.booking && status === 'pending' ? (
                    <>
                      <Link to={`/checkout/${row.booking.id}`} className="btn btn--primary btn--sm">
                        Pay now
                      </Link>
                      <button type="button" className="btn btn--secondary btn--sm" onClick={() => void cancel(row.booking as Booking)}>
                        Cancel
                      </button>
                    </>
                  ) : null}
                  {row.booking && status === 'paid' ? (
                    <Link to={`/bookings/${row.booking.id}`} className="btn btn--secondary btn--sm">
                      Booking details
                    </Link>
                  ) : null}
                  {status === 'none' || status === 'expired' || status === 'cancelled' ? <span>Book it from the summary above.</span> : null}
                </div>
              </li>
            )
          })}
        </ul>
      </section>
    </>
  )
}
