import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { EmptyState, ErrorMessage, PageHeader, Skeleton } from '../../components'
import type { ItineraryItemResponse, TripDayResponse, TripResponse } from '../../api/trips'
import { getTrip } from '../../api/trips'
import { useAsync } from '../../hooks/useAsync'

function toUtcDate(value: string): Date {
  return new Date(`${value}T00:00:00Z`)
}

function formatDayDate(value: string, options: Intl.DateTimeFormatOptions): string {
  return new Intl.DateTimeFormat('en-GB', { ...options, timeZone: 'UTC' }).format(toUtcDate(value))
}

function itemTitle(item: ItineraryItemResponse): string {
  if (item.title?.trim()) return item.title
  if (item.bookingId !== null) return `${item.itemType} booking #${item.bookingId}`
  if (item.hotelId !== null) return `Hotel reference #${item.hotelId}`
  if (item.activityId !== null) return `Activity reference #${item.activityId}`
  return item.itemType
}

function countItems(trip: TripResponse): number {
  return trip.days.reduce((total, day) => total + day.items.length, 0)
}

function DayStrip({
  days,
  activeDayNumber,
  onSelect,
}: {
  days: TripDayResponse[]
  activeDayNumber: number
  onSelect: (dayNumber: number) => void
}) {
  return (
    <nav className="trip-day-strip" aria-label="Trip days">
      {days.map((day) => (
        <button
          className={[
            'trip-day-strip__day',
            day.dayNumber === activeDayNumber ? 'trip-day-strip__day--active' : '',
          ]
            .filter(Boolean)
            .join(' ')}
          type="button"
          key={day.id}
          aria-pressed={day.dayNumber === activeDayNumber}
          aria-label={`Day ${day.dayNumber}, ${formatDayDate(day.dayDate, {
            weekday: 'short',
            day: 'numeric',
            month: 'short',
          })}`}
          onClick={() => onSelect(day.dayNumber)}
        >
          <span className="trip-day-strip__date">
            {formatDayDate(day.dayDate, { weekday: 'short', day: 'numeric' }).toUpperCase()}
          </span>
          <span className="trip-day-strip__destination">{day.items.length} items</span>
        </button>
      ))}
    </nav>
  )
}

function DayTimeline({ day }: { day: TripDayResponse }) {
  const items = [...day.items].sort(
    (first, second) => first.position - second.position || first.id - second.id,
  )

  if (items.length === 0) {
    return (
      <EmptyState
        title="No items planned for this day"
        description="Add an activity or note when you are ready."
      />
    )
  }

  return (
    <ol className="itinerary-timeline">
      {items.map((item) => (
        <li className="itinerary-timeline__item" key={item.id}>
          <time className="itinerary-timeline__time">
            {item.startTime ? item.startTime.slice(0, 5) : '—'}
          </time>
          <div className="itinerary-timeline__content">
            <p className="itinerary-timeline__type">{item.itemType}</p>
            <h3>{itemTitle(item)}</h3>
            {item.notes ? <p>{item.notes}</p> : null}
          </div>
        </li>
      ))}
    </ol>
  )
}

export function TripPlannerPage() {
  const { tripId = '' } = useParams()
  const id = Number(tripId)
  const validId = Number.isSafeInteger(id) && id > 0
  const detail = useAsync(() => getTrip(id), [id], { enabled: validId })
  const [daySelection, setDaySelection] = useState<{
    tripId: string
    dayNumber: number | null
  }>({ tripId, dayNumber: null })
  const selectedDayNumber = daySelection.tripId === tripId ? daySelection.dayNumber : null

  if (!validId) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <EmptyState title="Invalid trip id" action={<Link to="/trips">All trips</Link>} />
      </>
    )
  }

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Trip planner" subtitle="Loading your itinerary…" />
        <Skeleton lines={7} height={18} />
      </>
    )
  }

  if (detail.error) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <p className="trip-planner__back">
          <Link to="/trips">All trips</Link>
        </p>
      </>
    )
  }

  const trip = detail.data
  if (!trip) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <EmptyState
          title="This trip could not be found"
          description="It may have been deleted or is no longer available."
          action={<Link to="/trips">All trips</Link>}
        />
      </>
    )
  }

  const activeDay =
    trip.days.find((day) => day.dayNumber === selectedDayNumber) ?? trip.days[0] ?? null
  const totalItems = countItems(trip)

  return (
    <>
      <p className="breadcrumb">
        <Link to="/trips">All trips</Link>
      </p>
      <PageHeader
        title={trip.title}
        subtitle={`${trip.destination} · ${formatDayDate(trip.startDate, {
          day: 'numeric',
          month: 'short',
          year: 'numeric',
        })} - ${formatDayDate(trip.endDate, { day: 'numeric', month: 'short', year: 'numeric' })}`}
      />

      <div className="trip-planner">
        <div className="trip-planner__main">
          {trip.days.length > 0 ? (
            <>
              <DayStrip
                days={trip.days}
                activeDayNumber={activeDay?.dayNumber ?? 0}
                onSelect={(dayNumber) => setDaySelection({ tripId, dayNumber })}
              />
              {activeDay ? (
                <section className="trip-planner__day" aria-labelledby="active-trip-day">
                  <div className="trip-planner__day-heading">
                    <h2 id="active-trip-day">
                      Day {activeDay.dayNumber} ·{' '}
                      {formatDayDate(activeDay.dayDate, {
                        weekday: 'long',
                        day: 'numeric',
                        month: 'long',
                      })}
                    </h2>
                    <span>{activeDay.items.length} items</span>
                  </div>
                  <DayTimeline day={activeDay} />
                </section>
              ) : null}
            </>
          ) : (
            <EmptyState title="No days in this trip" />
          )}
        </div>

        <aside className="trip-planner__rail">
          <section className="trip-overview">
            <h2>Trip overview</h2>
            <dl>
              <div>
                <dt>Destination</dt>
                <dd>{trip.destination}</dd>
              </div>
              <div>
                <dt>Days</dt>
                <dd>{trip.days.length}</dd>
              </div>
              <div>
                <dt>Planned items</dt>
                <dd>{totalItems}</dd>
              </div>
            </dl>
          </section>
        </aside>
      </div>
    </>
  )
}
