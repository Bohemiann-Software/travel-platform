import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  Button,
  EmptyState,
  ErrorMessage,
  PageHeader,
  PriceTag,
  Skeleton,
  SummaryRail,
} from '../../components'
import { getPackageById, type PackageActivity, type PackageResponse } from '../../api/packages'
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
  const [chosenDeparture, setChosenDeparture] = useState<{
    packageId: number
    departureDate: string
  } | null>(null)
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
  const today = todayInIstanbul()
  const departures = (packageItem.departures ?? [])
    .filter((departure) => departure.departureDate > today)
    .sort((first, second) => first.departureDate.localeCompare(second.departureDate))
  const selectedDepartureDate =
    chosenDeparture?.packageId === packageItem.id ? chosenDeparture.departureDate : null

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

          {departures.length > 0 ? (
            <section aria-labelledby="package-departures">
              <h2 id="package-departures">Choose a departure</h2>
              <fieldset>
                <legend>Departure date</legend>
                <ul>
                  {departures.map((departure) => (
                    <li key={departure.departureDate}>
                      <label>
                        <input
                          type="radio"
                          name={`package-departure-${packageItem.id}`}
                          value={departure.departureDate}
                          checked={selectedDepartureDate === departure.departureDate}
                          onChange={() =>
                            setChosenDeparture({
                              packageId: packageItem.id,
                              departureDate: departure.departureDate,
                            })
                          }
                        />
                        {' '}
                        <time dateTime={departure.departureDate}>{departure.departureDate}</time>
                        {' · '}
                        Maximum group size: {departure.capacity}
                      </label>
                    </li>
                  ))}
                </ul>
              </fieldset>
            </section>
          ) : null}

          <section aria-labelledby="package-included">
            <h2 id="package-included">What is included</h2>
            <ul className="amenity-row">
              {packageItem.flightOrigin && packageItem.flightDestination ? (
                <li>
                  Flight {packageItem.flightOrigin} → {packageItem.flightDestination}
                  {packageItem.airline ? ` · ${packageItem.airline}` : ''}
                </li>
              ) : null}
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
            {!packageItem.flightOrigin
            && !packageItem.flightDestination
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
                amount={packageItem.pricePerPerson}
                currency={packageItem.currency}
                unit="per person"
              />
            }
            note="Booking is unavailable until the reservation system can verify remaining capacity."
            action={
              <Button variant="accent" block disabled>
                Book this package
              </Button>
            }
          >
            <p className="booking-rail__chosen">
              Package price · {packageItem.durationDays} days
            </p>
            <p className="booking-rail__chosen" aria-live="polite">
              {selectedDepartureDate
                ? `Departure · ${selectedDepartureDate}`
                : 'Choose a departure date.'}
            </p>
          </SummaryRail>
        </div>
      </div>
    </>
  )
}
