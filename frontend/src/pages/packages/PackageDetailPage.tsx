import { useEffect, useState } from 'react'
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
  getPackageItinerary,
  withStartingFlight,
  type PackageResponse,
} from '../../api/packages'
import { useAuth } from '../../auth/auth-context'
import { useAsync } from '../../hooks/useAsync'
import { ReviewSection } from '../reviews/ReviewSection'
import { StopsMap } from '../../components/map/StopsMap'
import { packageStops, type PackageStop } from './package-stops'
import { PackageDays } from './PackageDays'
import { useOriginCountry } from '../../lib/origin-country'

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
  const [originCountry] = useOriginCountry()
  const [booking, setBooking] = useState(false)
  const id = Number(packageId)
  const validId = Number.isSafeInteger(id) && id > 0
  const detail = useAsync(() => getPackageById(id), [id], { enabled: validId })

  // "#reviews" (the Write a review link of My bookings) opens the page at the reviews, once the package is on screen
  const packageLoaded = detail.data != null
  useEffect(() => {
    if (packageLoaded && location.hash === '#reviews') {
      document.getElementById('package-reviews')?.scrollIntoView?.({ behavior: 'smooth' })
    }
  }, [packageLoaded, location.hash])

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

  const hasStartingOptions = Boolean(packageItem.startingOptions?.length)
  const legacyMismatch = !hasStartingOptions && Boolean(originCountry)
    && packageItem.originCountryCode?.toUpperCase() !== originCountry.toUpperCase()
  const today = todayInIstanbul()
  const options = (packageItem.startingOptions ?? [])
    .filter((option) => option.departureDate > today
      && (!originCountry || option.countryCode?.toUpperCase() === originCountry.toUpperCase()))
    .sort((first, second) => first.departureDate.localeCompare(second.departureDate))
  const selectedOption = options.find((option) => option.key === searchParams.get('startingOption')
    && option.departureDate === searchParams.get('departure'))
  const startingRoutes = [...new Set(options.map((option) =>
    [option.flight.origin, option.flight.destination].filter(Boolean).join(' → ')).filter(Boolean))]
  const visiblePackage = withStartingFlight(packageItem, selectedOption?.flight ?? null)
  const itinerary = getPackageItinerary(visiblePackage)
  const stops = packageStops(itinerary)
  const mapStops = stops.flatMap((stop) =>
    stop.place ? [{ id: stop.id, name: stop.name, number: stop.number, lat: stop.place.lat, lon: stop.place.lon }] : [],
  )
  const departures = hasStartingOptions
    ? options.map((option) => ({ ...option, optionKey: option.key, flight: option.flight }))
    : (legacyMismatch ? [] : packageItem.departures ?? [])
      .filter((departure) => departure.departureDate > today)
      .sort((first, second) => first.departureDate.localeCompare(second.departureDate))
      .map((departure) => ({ ...departure, optionKey: undefined, flight: undefined, pricePerPerson: undefined }))
  const selectedDepartureDate = searchParams.get('departure')
  const selectedDeparture = departures.find(
    (departure) => departure.departureDate === selectedDepartureDate
      && (!hasStartingOptions || departure.optionKey === selectedOption?.key),
  )
  const travelerCount = Number(travelerCountInput)
  const validTravelerCount = isPositiveInteger(travelerCount)
  const remainingCapacity = selectedDeparture?.remainingCapacity
  const displayPrice = selectedOption?.pricePerPerson ?? (hasStartingOptions
    ? options.reduce<number | null>((lowest, option) =>
      lowest === null || option.pricePerPerson < lowest ? option.pricePerPerson : lowest, null)
    : packageItem.pricePerPerson)
  const canBook =
    Boolean(selectedDeparture) &&
    (!hasStartingOptions || Boolean(selectedOption)) &&
    remainingCapacity !== null &&
    remainingCapacity !== undefined &&
    remainingCapacity > 0 &&
    validTravelerCount &&
    travelerCount <= remainingCapacity

  const updateDeparture = (departureDate: string, optionKey?: string) => {
    const next = new URLSearchParams(searchParams)
    next.set('departure', departureDate)
    if (optionKey) next.set('startingOption', optionKey)
    else next.delete('startingOption')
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
        ...(selectedOption?.key ? { startingOptionKey: selectedOption.key } : {}),
        travelerCount,
        serviceStartDate: selectedDeparture.departureDate,
        serviceEndDate: packageEndDate(selectedDeparture.departureDate, packageItem.durationDays),
        totalAmount: (selectedOption?.pricePerPerson ?? packageItem.pricePerPerson) * travelerCount,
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
              <fieldset className="dep-fieldset">
                <legend className="visually-hidden">Departure date</legend>
                <ul className="dep-list">
                  {departures.map((departure) => {
                    const unavailable = departure.remainingCapacity == null
                    const soldOut = departure.remainingCapacity === 0
                    const availability = unavailable
                      ? 'Availability unavailable'
                      : soldOut
                        ? 'Sold out'
                        : `${departure.remainingCapacity} of ${departure.capacity} seats left`
                    const spoken = unavailable
                      ? 'Availability unavailable'
                      : soldOut
                        ? 'Sold out'
                        : `${departure.remainingCapacity} of ${departure.capacity} seats available`
                    const chosen = selectedDepartureDate === departure.departureDate
                      && (!hasStartingOptions || Boolean(selectedOption && departure.optionKey === selectedOption.key))
                    const start = new Date(`${departure.departureDate}T12:00:00Z`)
                    const end = new Date(`${packageEndDate(departure.departureDate, packageItem.durationDays)}T12:00:00Z`)
                    const part = (date: Date, options: Intl.DateTimeFormatOptions) =>
                      new Intl.DateTimeFormat('en-GB', { ...options, timeZone: 'UTC' }).format(date)
                    return (
                      <li key={departure.optionKey ?? departure.departureDate}>
                        <label className={`dep-card${chosen ? ' dep-card--chosen' : ''}${unavailable || soldOut ? ' dep-card--off' : ''}`}>
                          <input
                            type="radio"
                            name={`package-departure-${packageItem.id}`}
                            value={departure.departureDate}
                            aria-label={`${departure.departureDate}${departure.flight ? ` · ${departure.flight.origin} to ${departure.flight.destination}` : ''} · ${spoken}`}
                            checked={chosen}
                            disabled={unavailable || soldOut}
                            onChange={() => updateDeparture(departure.departureDate, departure.optionKey)}
                          />
                          <span className="dep-card__day">{part(start, { day: 'numeric' })}</span>
                          <span className="dep-card__month">{part(start, { month: 'short', year: 'numeric' })}</span>
                          <time className="dep-card__range" dateTime={departure.departureDate}>
                            {part(start, { weekday: 'short' })} to {part(end, { weekday: 'short', day: 'numeric', month: 'short' })}
                          </time>
                          <span className="dep-card__seats">{availability}</span>
                          {departure.flight ? (
                            <span className="dep-card__seats">
                              {departure.flight.origin} → {departure.flight.destination} · {departure.flight.airline}
                              {' · '}{departure.pricePerPerson} {packageItem.currency} per person
                            </span>
                          ) : null}
                        </label>
                      </li>
                    )
                  })}
                </ul>
              </fieldset>
            ) : (
              <p>{(hasStartingOptions && originCountry) || legacyMismatch
                ? 'No upcoming starting flights are available from your selected country.'
                : 'No upcoming departures are available for this package.'}</p>
            )}
          </section>

          {(packageItem.hotels?.length ?? 0) + (packageItem.activities?.length ?? 0) + (packageItem.days?.length ?? 0) > 0
            || itinerary.some((entry) => entry.kind === 'flight') ? (
            <PackageDays
              pkg={visiblePackage}
              startDate={selectedDeparture?.departureDate ?? departures[0]?.departureDate ?? null}
              travelers={Math.max(1, Number(travelerCountInput) || 1)}
            />
          ) : null}

          <section aria-labelledby="package-included">
            <h2 id="package-included">What is included</h2>
            <ol className="package-itinerary">
              {hasStartingOptions && !selectedOption ? (
                <li>
                  Starting flight · {startingRoutes.length
                    ? `${startingRoutes.join(', ')} · Choose a departure to see your flight.`
                    : `No upcoming starting flights are available${originCountry ? ' from your selected country' : ''}.`}
                </li>
              ) : null}
              {itinerary.map((entry) => {
                if (entry.kind === 'flight') {
                  const { flight } = entry
                  const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
                  const details = [
                    route,
                    flight.airline,
                    flight.flightNumber,
                    flight.departureAt?.replace('T', ' '),
                    flight.flightId && !flight.flightNumber ? `ID ${flight.flightId}` : '',
                  ].filter(Boolean)
                  return details.length > 0 ? (
                    <li key={`flight-${entry.displayOrder}`}>
                      {selectedOption && entry.displayOrder === -1 ? 'Starting flight' : 'Flight'} {details.join(' · ')}
                    </li>
                  ) : null
                }
                if (entry.kind === 'hotel') {
                  const { hotel } = entry
                  const stop = stops.find((item) => item.id === `hotel-${hotel.hotelId}`)
                  return (
                    <li key={`hotel-${hotel.hotelId}`}>
                      <StopBadge stop={stop} />
                      {`${hotel.name?.trim() || `Hotel reference #${hotel.hotelId}`} · ${hotel.nights} ${
                        hotel.nights === 1 ? 'night' : 'nights'
                      }`}
                    </li>
                  )
                }
                const { activity } = entry
                const stop = stops.find((item) => item.id === `activity-${activity.activityId}`)
                return (
                  <li key={`activity-${activity.activityId}`}>
                    <StopBadge stop={stop} />
                    <b>Day {activity.dayNumber}</b>
                    {' · '}
                    {activity.name?.trim() || `Activity reference #${activity.activityId}`}
                    {activity.city ? `, ${activity.city}` : ''}
                    {activity.durationMinutes ? ` · ${activity.durationMinutes} min` : ''}
                  </li>
                )
              })}
            </ol>
            {itinerary.length === 0 && !hasStartingOptions ? (
              <p className="field__hint">No included items are listed for this package.</p>
            ) : null}
          </section>

          {mapStops.length > 0 ? (
            <section aria-labelledby="package-map">
              <h2 id="package-map">On the map</h2>
              <StopsMap
                stops={mapStops}
                description={`Map of ${mapStops.length} stops of this package, numbered in the order of the programme`}
                height={380}
                connect={false}
              />
              <p className="field__hint">The numbers follow the list above. The map of each day, further up, shows the way between its stops.</p>
            </section>
          ) : null}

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
              displayPrice === null ? <span>Choose an available starting flight</span> : (
                <>
                  {hasStartingOptions && !selectedOption ? <span>From </span> : null}
                  <PriceTag
                    amount={displayPrice * (validTravelerCount ? travelerCount : 1)}
                    currency={packageItem.currency}
                    unit={
                      validTravelerCount
                        ? `for ${travelerCount} traveller${travelerCount === 1 ? '' : 's'}`
                        : undefined
                    }
                  />
                </>
              )
            }
            note={
              <>
                {packageItem.discountPercent && (selectedOption?.originalPricePerPerson ?? (!hasStartingOptions ? packageItem.originalPricePerPerson : null)) ? (
                  <strong className="booking-rail__deal">
                    {packageItem.discountPercent}% off: was {packageItem.currency} {(selectedOption?.originalPricePerPerson ?? packageItem.originalPricePerPerson)?.toFixed(2)} per person.
                  </strong>
                ) : null}{' '}
                The final price and remaining capacity are confirmed when your booking is created.
              </>
            }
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

/** The number of a stop, the same as on the map, and its time when the admin gave one. */
function StopBadge({ stop }: { stop: PackageStop | undefined }) {
  if (!stop) return null
  return (
    <>
      <span className="stop-badge" aria-label={`Stop ${stop.number}`}>
        {stop.number}
      </span>
      {stop.time ? <span className="stop-time">{stop.time} </span> : null}
    </>
  )
}
