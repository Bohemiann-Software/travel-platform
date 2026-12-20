import { useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { StopsMap, type Stop } from '../../components/map/StopsMap'
import { distanceKm, estimateMinutes, formatKm, formatMinutes } from '../../lib/geo'
import type { PackageResponse } from '../../api/packages'
import { packageDays, type DayEvent } from './package-days'

const KIND_LABEL: Record<DayEvent['kind'], string> = {
  flight: 'Flight',
  checkin: 'Stay',
  checkout: 'Stay',
  leave: 'Stay',
  return: 'Stay',
  activity: 'Thing to do',
}

function addDays(date: string, days: number): string {
  const value = new Date(`${date}T12:00:00Z`)
  value.setUTCDate(value.getUTCDate() + days)
  return value.toISOString().slice(0, 10)
}

function dayName(date: string): string {
  return new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' }).format(
    new Date(`${date}T12:00:00Z`),
  )
}

/** The photos of one stop: the one in the middle is big, the ones beside it small, and a click brings one forward. */
function PhotoStrip({ photos, label }: { photos: string[]; label: string }) {
  const [at, setAt] = useState(0)
  if (photos.length === 0) return null
  const current = Math.min(at, photos.length - 1)
  return (
    <div className="photo-strip" role="group" aria-label={`Photos of ${label}`}>
      {photos.map((url, index) => (
        <button
          key={url}
          type="button"
          className={`photo-strip__item${index === current ? ' photo-strip__item--main' : ''}`}
          aria-label={`Show photo ${index + 1} of ${photos.length}`}
          aria-pressed={index === current}
          onClick={() => setAt(index)}
        >
          <img src={url} alt={index === current ? label : ''} loading="lazy" />
        </button>
      ))}
    </div>
  )
}

/**
 * The package day by day: the days on top, what the admin wrote about the chosen day, then what happens in it in
 * order (check-in, things to do with their time, descriptions and photos), and the map of the day below. The
 * stay and the flight have a button to their own pages.
 */
export function PackageDays({
  pkg,
  startDate,
  travelers,
  renderDayEditor,
  preview = false,
}: {
  pkg: PackageResponse
  /** The departure the traveller picked, or the first one: the dates of the stay come from it. */
  startDate: string | null
  travelers: number
  /** The admin form puts the fields for the text of the chosen day under the days. */
  renderDayEditor?: (day: number) => ReactNode
  /** In the admin preview the buttons to the pages of the stay and the flight stay off. */
  preview?: boolean
}) {
  const days = packageDays(pkg)
  const [active, setActive] = useState(0)
  const [openFlight, setOpenFlight] = useState<string | null>(null)
  const [leg, setLeg] = useState<string | null>(null)
  const mapBox = useRef<HTMLDivElement | null>(null)
  const view = days[Math.min(active, days.length - 1)]
  if (!view) return null

  const stops: Stop[] = view.events.flatMap((event, index) =>
    typeof event.lat === 'number' && typeof event.lon === 'number'
      ? [
          {
            id: event.id,
            name: event.title,
            lat: event.lat,
            lon: event.lon,
            number: index + 1,
            tone: event.kind === 'activity' ? ('stop' as const) : event.kind === 'flight' ? ('airport' as const) : ('hotel' as const),
          },
        ]
      : [],
  )

  // the way from a stop to the next one that has a place: the distance and a time, on foot or by car
  const hop = (index: number): { id: string; text: string } | null => {
    const from = view.events[index]
    if (typeof from.lat !== 'number' || typeof from.lon !== 'number') return null
    const next = view.events.slice(index + 1).find((event) => typeof event.lat === 'number' && typeof event.lon === 'number')
    if (!next || typeof next.lat !== 'number' || typeof next.lon !== 'number') return null
    const km = distanceKm({ lat: from.lat, lon: from.lon }, { lat: next.lat, lon: next.lon })
    const mode = km > 3 ? 'driving' : 'walking'
    return {
      id: `${from.id}>${next.id}`,
      text: `${formatKm(km)} · about ${formatMinutes(estimateMinutes(km, mode))} ${mode === 'walking' ? 'on foot' : 'by car'} to the next stop`,
    }
  }

  const hotelHref = (event: DayEvent): string | null => {
    const hotel = event.hotel
    if (!hotel?.source || !hotel.externalId) return null
    const params = new URLSearchParams({ adults: String(travelers), rooms: '1', currency: pkg.currency })
    if (startDate) {
      params.set('checkIn', addDays(startDate, view.day - 1))
      params.set('checkOut', addDays(startDate, view.day - 1 + hotel.nights))
    }
    return `/hotels/${encodeURIComponent(hotel.source)}/${encodeURIComponent(hotel.externalId)}?${params.toString()}`
  }

  return (
    <section className="pkg-days" aria-labelledby="pkg-days">
      <h2 id="pkg-days">Day by day</h2>
      <nav className="planner-days" aria-label="Days of the package">
        {days.map((day, index) => (
          <button
            key={day.day}
            type="button"
            className={`planner-days__day${index === active ? ' planner-days__day--active' : ''}`}
            aria-pressed={index === active}
            onClick={() => setActive(index)}
          >
            <strong>Day {day.day}</strong>
            <span>{startDate ? dayName(addDays(startDate, day.day - 1)) : `${day.events.length} stops`}</span>
          </button>
        ))}
      </nav>

      {renderDayEditor ? renderDayEditor(view.day) : null}

      {view.title || view.body ? (
        <div className="pkg-day-info">
          {view.title ? <h3>{view.title}</h3> : null}
          {view.body ? <p>{view.body}</p> : null}
        </div>
      ) : null}

      {view.events.length === 0 ? <p className="field__hint">Nothing is planned for this day.</p> : null}
      <ol className="pkg-events">
        {view.events.map((event, index) => {
          const href = !preview && event.hotel ? hotelHref(event) : null
          const flightPage = !preview && event.flight?.offerId
            ? `/flights/${encodeURIComponent(event.flight.offerId)}?adults=${travelers}`
            : null
          return (
            <li key={event.id} className={`pkg-event pkg-event--${event.kind}`}>
              <div className="pkg-event__text">
                <p className="pkg-event__head">
                  <b className="pkg-event__no">{index + 1}</b>
                  <span className="pkg-event__kind">{KIND_LABEL[event.kind]}</span>
                  {event.time ? <time className="pkg-event__time">{event.time}</time> : null}
                </p>
                <h3>{event.title}</h3>
                {event.text ? <p>{event.text}</p> : null}
                {event.activity?.durationMinutes ? <p className="field__hint">{event.activity.durationMinutes} min</p> : null}
                {event.hotel ? (
                  <p className="field__hint pkg-event__hotel">
                    {event.hotel.stars ? `${'★'.repeat(Math.min(5, Math.round(event.hotel.stars)))} ` : ''}
                    {event.kind === 'checkin' ? `${event.hotel.nights} ${event.hotel.nights === 1 ? 'night' : 'nights'}` : ''}
                    {event.hotel.address ? `${event.kind === 'checkin' ? ' · ' : ''}${event.hotel.address}` : ''}
                    {event.hotel.city ? ` · ${event.hotel.city}` : ''}
                  </p>
                ) : null}
                <div className="summary-card__actions">
                  {href ? (
                    <Link to={href} className="btn btn--secondary btn--sm">
                      Hotel details
                    </Link>
                  ) : null}
                  {event.kind === 'flight' && flightPage ? (
                    <Link to={flightPage} className="btn btn--secondary btn--sm">
                      Flight details
                    </Link>
                  ) : null}
                  {event.kind === 'flight' && event.flight ? (
                    <button
                      type="button"
                      className="btn btn--ghost btn--sm"
                      aria-expanded={openFlight === event.id}
                      onClick={() => setOpenFlight((current) => (current === event.id ? null : event.id))}
                    >
                      {openFlight === event.id ? 'Hide times' : 'Show times'}
                    </button>
                  ) : null}
                </div>
                {openFlight === event.id && event.flight ? (
                  <dl className="pkg-event__facts">
                    <dt>Leaves</dt>
                    <dd>{event.flight.departureAt?.replace('T', ' ') ?? 'to be confirmed'}</dd>
                    <dt>Arrives</dt>
                    <dd>{event.flight.arrivalAt?.replace('T', ' ') ?? 'to be confirmed'}</dd>
                    {event.flight.durationMinutes ? (
                      <>
                        <dt>Takes</dt>
                        <dd>
                          {Math.floor(event.flight.durationMinutes / 60)} h {event.flight.durationMinutes % 60} min
                        </dd>
                      </>
                    ) : null}
                    {typeof event.flight.stops === 'number' ? (
                      <>
                        <dt>Stops</dt>
                        <dd>{event.flight.stops === 0 ? 'Direct' : event.flight.stops}</dd>
                      </>
                    ) : null}
                  </dl>
                ) : null}
              </div>
              <PhotoStrip photos={event.photos} label={event.title} />
              {hop(index) ? (
                <p className="pkg-event__hop">
                  {hop(index)?.text}
                  {' '}
                  <button
                    type="button"
                    className="pkg-event__hop-button"
                    onClick={() => {
                      setLeg(hop(index)?.id ?? null)
                      mapBox.current?.scrollIntoView({ behavior: 'smooth', block: 'center' })
                    }}
                  >
                    Show on the map
                  </button>
                </p>
              ) : null}
            </li>
          )
        })}
      </ol>

      {stops.length > 0 ? (
        <div className="pkg-days__map" ref={mapBox}>
          <StopsMap stops={stops} compact legId={leg} onLegChange={setLeg} description={`Map of day ${view.day}`} height={380} />
        </div>
      ) : null}
    </section>
  )
}
