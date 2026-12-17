import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  Button,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  PageHeader,
  PriceTag,
  Skeleton,
  SummaryRail,
  useToast,
} from '../../components'
import { createBooking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import {
  getPackageById,
  getPackageFlights,
  type PackageActivity,
  type PackageResponse,
} from '../../api/packages'
import { useAuth } from '../../auth/auth-context'
import { useAsync } from '../../hooks/useAsync'
import { ReviewSection } from '../reviews/ReviewSection'

function todayInIstanbul(): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Europe/Istanbul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date())
  const value = (type: string) => parts.find((part) => part.type === type)?.value
  return `${value('year')}-${value('month')}-${value('day')}`
}

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

function packageEndDate(departureDate: string, durationDays: number): string {
  const endDate = new Date(`${departureDate}T00:00:00Z`)
  endDate.setUTCDate(endDate.getUTCDate() + Math.max(0, durationDays - 1))
  return endDate.toISOString().slice(0, 10)
}

function isPositiveInteger(value: number): boolean {
  return Number.isSafeInteger(value) && value > 0
}

function activitiesByDay(packageItem: PackageResponse): Array<[number, PackageActivity[]]> {
  const grouped = new Map<number, PackageActivity[]>()
  for (const activity of packageItem.activities ?? []) {
    const activities = grouped.get(activity.dayNumber) ?? []
    activities.push(activity)
    grouped.set(activity.dayNumber, activities)
  }
  return [...grouped.entries()]
    .map(([dayNumber, activities]): [number, PackageActivity[]] => [
      dayNumber,
      activities.sort((first, second) => first.activityId - second.activityId),
    ])
    .sort(([firstDay], [secondDay]) => firstDay - secondDay)
}

export function PackageDetailPage() {
  const { packageId = '' } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [travelerCountInput, setTravelerCountInput] = useState(
    () => searchParams.get('travelers') ?? '1',
  )
  const { isAuthenticated, status } = useAuth()
  const { showToast } = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [booking, setBooking] = useState(false)
  const id = Number(packageId)
  const validId = Number.isSafeInteger(id) && id > 0
  const detail = useAsync(() => getPackageById(id), [id], { enabled: validId })

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Package" subtitle="Loading package details…" />
        <Skeleton lines={7} height={18} />
      </>
    )
  }

  if (detail.error) {
    return (
      <>
        <PageHeader title="Package" />
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to="/packages">All packages</Link>
        </p>
      </>
    )
  }

  const packageItem = detail.data
  if (!packageItem) {
    return (
      <>
        <PageHeader title="Package" />
        <EmptyState
          title="This package could not be found"
          description="It may no longer be available."
          action={<Link to="/packages">All packages</Link>}
        />
      </>
    )
  }

  const activities = activitiesByDay(packageItem)
  const flights = getPackageFlights(packageItem)
  const today = todayInIstanbul()
  const departures = (packageItem.departures ?? [])
    .filter((departure) => departure.departureDate > today)
    .sort((first, second) => first.departureDate.localeCompare(second.departureDate))
  const selectedDepartureDate = searchParams.get('departure')
  const selectedDeparture = departures.find(
    (departure) => departure.departureDate === selectedDepartureDate,
  )
  const travelerCount = Number(travelerCountInput)
  const validTravelerCount = isPositiveInteger(travelerCount)
  const remainingCapacity = selectedDeparture?.remainingCapacity
  const canBook =
    Boolean(selectedDeparture) &&
    remainingCapacity !== null &&
    remainingCapacity !== undefined &&
    remainingCapacity > 0 &&
    validTravelerCount &&
    travelerCount <= remainingCapacity

  const updateDeparture = (departureDate: string) => {
    const next = new URLSearchParams(searchParams)
    next.set('departure', departureDate)
    setSearchParams(next, { replace: true })
  }

  const updateTravelerCount = (value: string) => {
    setTravelerCountInput(value)
    const next = new URLSearchParams(searchParams)
    if (value) next.set('travelers', value)
    else next.delete('travelers')
    setSearchParams(next, { replace: true })
  }

  const bookPackage = async () => {
    if (!selectedDeparture || !canBook) return
    if (!isAuthenticated) {
      navigate(`/login?next=${encodeURIComponent(`${location.pathname}${location.search}`)}`)
      return
    }

    setBooking(true)
    try {
      const created = await createBooking({
        itemType: 'PACKAGE',
        packageId: packageItem.id,
        travelerCount,
        serviceStartDate: selectedDeparture.departureDate,
        serviceEndDate: packageEndDate(selectedDeparture.departureDate, packageItem.durationDays),
        totalAmount: packageItem.pricePerPerson * travelerCount,
        currency: packageItem.currency,
        snapshotDetails: {
          packageTitle: packageItem.title,
          city: packageItem.destination,
        },
      })
      navigate(`/checkout/${created.id}`)
    } catch (cause) {
      showToast(
        cause instanceof ApiError ? cause.message : 'The booking could not be created.',
        'error',
      )
      if (cause instanceof ApiError && cause.status === 409) detail.reload()
    } finally {
      setBooking(false)
    }
  }

  return (
    <>
      <p className="breadcrumb">
        <Link to="/packages">All packages</Link>
      </p>

      <h1>{packageItem.title}</h1>
      <p className="hotel-head__meta">
        <span>{packageItem.destination}</span>
        <span>
          {packageItem.durationDays} days · {packageNights(packageItem)} nights
        </span>
      </p>

      <div className="hotel-detail">
        <div className="hotel-detail__main">
          {packageItem.description ? (
            <section aria-labelledby="package-description">
              <h2 id="package-description">About this package</h2>
              <p>{packageItem.description}</p>
            </section>
          ) : null}

          <section aria-labelledby="package-departures">
            <h2 id="package-departures">Choose a departure</h2>
            {departures.length > 0 ? (
              <fieldset>
                <legend>Departure date</legend>
                <ul>
                  {departures.map((departure) => {
                    const unavailable = departure.remainingCapacity == null
                    const soldOut = departure.remainingCapacity === 0
                    const availability = unavailable
                      ? 'Availability unavailable'
                      : soldOut
                        ? 'Sold out'
                        : `${departure.remainingCapacity} of ${departure.capacity} seats available`
                    return (
                      <li key={departure.departureDate}>
                        <label>
                          <input
                            type="radio"
                            name={`package-departure-${packageItem.id}`}
                            value={departure.departureDate}
                            checked={selectedDepartureDate === departure.departureDate}
                            disabled={unavailable || soldOut}
                            onChange={() => updateDeparture(departure.departureDate)}
                          />
                          {' '}
                          <time dateTime={departure.departureDate}>{departure.departureDate}</time>
                          {' · '}
                          {availability}
                        </label>
                      </li>
                    )
                  })}
                </ul>
              </fieldset>
            ) : (
              <p>No upcoming departures are available for this package.</p>
            )}
          </section>

          <section aria-labelledby="package-included">
            <h2 id="package-included">What is included</h2>
            <ul className="amenity-row">
              {flights.map((flight, index) => {
                const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
                const details = [
                  route,
                  flight.airline,
                  flight.flightId ? `ID ${flight.flightId}` : '',
                ].filter(Boolean)
                return details.length > 0 ? (
                  <li key={`${flight.flightId ?? 'manual'}-${index}`}>
                    Flight {details.join(' · ')}
                  </li>
                ) : null
              })}
              {(packageItem.hotels ?? []).map((hotel) => (
                <li key={hotel.hotelId}>
                  {`${hotel.name?.trim() || `Hotel reference #${hotel.hotelId}`} · ${hotel.nights} ${
                    hotel.nights === 1 ? 'night' : 'nights'
                  }`}
                </li>
              ))}
              {activities.map(([dayNumber, dayActivities]) => (
                <li key={dayNumber}>
                  <b>Day {dayNumber}</b>
                  {dayActivities.map((activity) => (
                    <span key={activity.activityId}>
                      {' · '}
                      {activity.name?.trim() || `Activity reference #${activity.activityId}`}
                      {activity.city ? `, ${activity.city}` : ''}
                      {activity.durationMinutes ? ` · ${activity.durationMinutes} min` : ''}
                    </span>
                  ))}
                </li>
              ))}
            </ul>
            {flights.length === 0
            && (packageItem.hotels ?? []).length === 0
            && activities.length === 0 ? (
              <p className="field__hint">No included items are listed for this package.</p>
            ) : null}
          </section>

          <section aria-labelledby="package-reviews">
            <h2 id="package-reviews">Reviews</h2>
            <ReviewSection
              packageId={packageItem.id}
              ourRating={packageItem.ourRating}
              subject="package"
            />
          </section>
        </div>

        <div className="hotel-detail__rail">
          <SummaryRail
            title="Your package"
            totalValue={
              <PriceTag
                amount={packageItem.pricePerPerson * (validTravelerCount ? travelerCount : 1)}
                currency={packageItem.currency}
                unit={
                  validTravelerCount
                    ? `for ${travelerCount} traveller${travelerCount === 1 ? '' : 's'}`
                    : undefined
                }
              />
            }
            note="The final price and remaining capacity are confirmed when your booking is created."
            action={
              <>
                <FormField id="package-travelers" label="Travellers">
                  <Input
                    id="package-travelers"
                    type="number"
                    min={1}
                    max={remainingCapacity ?? undefined}
                    step={1}
                    required
                    value={travelerCountInput}
                    onChange={(event) => updateTravelerCount(event.target.value)}
                  />
                </FormField>
                {!validTravelerCount ? (
                  <p className="field__hint" role="alert">
                    Enter at least one traveller.
                  </p>
                ) : selectedDeparture &&
                    remainingCapacity !== undefined &&
                    remainingCapacity !== null &&
                    travelerCount > remainingCapacity ? (
                  <p className="field__hint" role="alert">
                    Only {remainingCapacity} {remainingCapacity === 1 ? 'seat is' : 'seats are'} left
                    on this departure.
                  </p>
                ) : null}
                <Button
                  variant="accent"
                  block
                  disabled={!canBook || status === 'loading'}
                  loading={booking}
                  onClick={bookPackage}
                >
                  Book this package
                </Button>
              </>
            }
          >
            <p className="booking-rail__chosen">
              Package price · {packageItem.durationDays} days
            </p>
            <p className="booking-rail__chosen" aria-live="polite">
              {selectedDepartureDate
                ? selectedDeparture
                  ? `Departure · ${selectedDepartureDate} · ${remainingCapacity ?? 0} seats left`
                  : 'Choose an available departure date.'
                : 'Choose a departure date.'}
            </p>
          </SummaryRail>
        </div>
      </div>
    </>
  )
}
