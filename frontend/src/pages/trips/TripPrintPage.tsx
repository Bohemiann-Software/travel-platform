import { Link, useParams } from 'react-router-dom'
import { BrandMark, Button, EmptyState, ErrorMessage, PageHeader, Skeleton } from '../../components'
import type { ItineraryItemResponse, TripResponse } from '../../api/trips'
import { getTrip } from '../../api/trips'
import { useAsync } from '../../hooks/useAsync'

function formatPrintDate(value: string, options: Intl.DateTimeFormatOptions): string {
  return new Intl.DateTimeFormat('en-GB', { ...options, timeZone: 'UTC' }).format(
    new Date(`${value}T00:00:00Z`),
  )
}

function printItemTitle(item: ItineraryItemResponse): string {
  if (item.title?.trim()) return item.title
  if (item.bookingId !== null) return `${item.itemType} booking #${item.bookingId}`
  if (item.hotelId !== null) return `Hotel reference #${item.hotelId}`
  if (item.activityId !== null) return `Activity reference #${item.activityId}`
  return item.itemType
}

function tripSubtitle(trip: TripResponse): string {
  const start = formatPrintDate(trip.startDate, { day: 'numeric', month: 'short', year: 'numeric' })
  const end = formatPrintDate(trip.endDate, { day: 'numeric', month: 'short', year: 'numeric' })
  return `${trip.destination} · ${start} - ${end}`
}

export function TripPrintPage() {
  const { tripId = '' } = useParams()
  const id = Number(tripId)
  const validId = Number.isSafeInteger(id) && id > 0
  const detail = useAsync(() => getTrip(id), [id], { enabled: validId })

  if (!validId) {
    return (
      <>
        <PageHeader title="Trip plan" />
        <EmptyState title="Invalid trip id" action={<Link to="/trips">All trips</Link>} />
      </>
    )
  }

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Trip plan" subtitle="Loading your itinerary…" />
        <Skeleton lines={7} height={18} />
      </>
    )
  }

  if (detail.error) {
    return (
      <>
        <PageHeader title="Trip plan" />
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <Link className="trip-print__back no-print" to={`/trips/${id}`}>
          Back to itinerary
        </Link>
      </>
    )
  }

  const trip = detail.data
  if (!trip) {
    return (
      <>
        <PageHeader title="Trip plan" />
        <EmptyState
          title="This trip could not be found"
          description="It may have been deleted or is no longer available."
          action={<Link to="/trips">All trips</Link>}
        />
      </>
    )
  }

  return (
    <main className="trip-print">
      <p className="trip-print__brand">
        <BrandMark className="trip-print__mark" />
        Shahrud
      </p>
      <header className="trip-print__header">
        <div>
          <h1>{trip.title}</h1>
          <p>{tripSubtitle(trip)}</p>
        </div>
        <div className="trip-print__actions no-print">
          <Link className="btn btn--secondary" to={`/trips/${trip.id}`}>
            Back to itinerary
          </Link>
          <Button variant="accent" className="no-print" onClick={() => window.print()}>
            Print plan
          </Button>
        </div>
      </header>

      {trip.days.length > 0 ? (
        trip.days.map((day) => {
          const items = [...day.items].sort(
            (first, second) => first.position - second.position || first.id - second.id,
          )

          return (
            <section className="trip-print__day" key={day.id}>
              <h2>
                Day {day.dayNumber} ·{' '}
                {formatPrintDate(day.dayDate, {
                  weekday: 'long',
                  day: 'numeric',
                  month: 'long',
                  year: 'numeric',
                })}
              </h2>
              {items.length > 0 ? (
                <ol className="trip-print__items">
                  {items.map((item) => (
                    <li className="trip-print__item" key={item.id}>
                      {item.startTime ? (
                        <time dateTime={item.startTime}>
                          {item.startTime.slice(0, 5)}
                        </time>
                      ) : null}
                      <div>
                        <h3>{printItemTitle(item)}</h3>
                        <p className="trip-print__type">{item.itemType}</p>
                        {item.notes ? <p>{item.notes}</p> : null}
                      </div>
                    </li>
                  ))}
                </ol>
              ) : (
                <p>No items planned for this day.</p>
              )}
            </section>
          )
        })
      ) : (
        <EmptyState title="No days in this itinerary" />
      )}
    </main>
  )
}
