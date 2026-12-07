import { Link, useParams } from 'react-router-dom'
import {
  Button,
  EmptyState,
  ErrorMessage,
  PageHeader,
  PriceTag,
  Skeleton,
  SummaryRail,
  useToast,
} from '../../components'
import { getPackageById, type PackageResponse } from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

function activitiesByDay(packageItem: PackageResponse): Array<[number, number[]]> {
  const grouped = new Map<number, number[]>()
  for (const activity of packageItem.activities ?? []) {
    const activityIds = grouped.get(activity.dayNumber) ?? []
    activityIds.push(activity.activityId)
    grouped.set(activity.dayNumber, activityIds)
  }
  return [...grouped.entries()].sort(([firstDay], [secondDay]) => firstDay - secondDay)
}

export function PackageDetailPage() {
  const { packageId = '' } = useParams()
  const id = Number(packageId)
  const validId = Number.isSafeInteger(id) && id > 0
  const { showToast } = useToast()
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
                  {`Hotel reference #${hotel.hotelId} · ${hotel.nights} ${
                    hotel.nights === 1 ? 'night' : 'nights'
                  }`}
                </li>
              ))}
              {activities.map(([dayNumber, activityIds]) => (
                <li key={dayNumber}>
                  <b>Day {dayNumber}</b>
                  {activityIds.map((activityId) => (
                    <span key={activityId}> · Activity reference #{activityId}</span>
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
        </div>

        <div className="hotel-detail__rail">
          <SummaryRail
            title="Your package"
            totalValue={
              <PriceTag amount={packageItem.pricePerPerson} currency="EUR" unit="per person" />
            }
            note="Departure and traveller options will be available when package booking is connected."
            action={
              <Button
                variant="accent"
                block
                onClick={() =>
                  showToast('The package booking flow is not connected yet.', 'info')
                }
              >
                Book this package
              </Button>
            }
          >
            <p className="booking-rail__chosen">
              Package price · {packageItem.durationDays} days
            </p>
          </SummaryRail>
        </div>
      </div>
    </>
  )
}
