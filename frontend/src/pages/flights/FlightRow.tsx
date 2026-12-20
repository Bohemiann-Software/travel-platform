import { Link } from 'react-router-dom'
import { Badge } from '../../components'
import type { FlightOffer, FlightSlice } from '../../api/flights'
import {
  dayOffset,
  formatDuration,
  localDay,
  localTime,
  flightNumbers,
  money,
  stopsLabel,
} from './flight-format'

/** One direction of the trip: departs, route line, arrives. */
export function SliceLine({ slice, showDay = false }: { slice: FlightSlice; showDay?: boolean }) {
  const offset = dayOffset(slice.departingAtLocal, slice.arrivingAtLocal)
  return (
    <div className="flight-slice">
      <div className="flight-slice__point">
        <span className="flight-slice__time">{localTime(slice.departingAtLocal)}</span>
        <span className="flight-slice__code">
          {slice.originCode}
          {showDay ? ` · ${localDay(slice.departingAtLocal)}` : ''}
        </span>
      </div>

      <div className="flight-slice__route">
        <span className="flight-slice__line" aria-hidden="true">
          {Array.from({ length: slice.stops }).map((_, index) => (
            <span key={index} className="flight-slice__dot" />
          ))}
        </span>
        <span className="flight-slice__meta">
          {stopsLabel(slice.stops, slice.stopAirports)} · {formatDuration(slice.durationMinutes)}
        </span>
      </div>

      <div className="flight-slice__point">
        <span className="flight-slice__time">
          {localTime(slice.arrivingAtLocal)}
          {offset > 0 ? <sup title={`${offset} day later`}> +{offset}</sup> : null}
        </span>
        <span className="flight-slice__code">
          {slice.destinationCode}
          {showDay ? ` · ${localDay(slice.arrivingAtLocal)}` : ''}
        </span>
      </div>
    </div>
  )
}

/**
 * One offer in the result list, laid out like design screen 03: departs,
 * route line with stops and duration, arrives, carrier, fare and the compare
 * box. The fare is the offer total divided by all passengers, so the label
 * says "per passenger".
 */
export function FlightRow({
  offer,
  detailHref,
  compared,
  compareDisabled,
  onCompareChange,
  tripState = 'idle',
  onAddToTrip,
  addLabel = 'Choose',
}: {
  offer: FlightOffer
  detailHref: string
  compared: boolean
  compareDisabled: boolean
  onCompareChange: (next: boolean) => void
  /** Whether this flight is already in My trips, or is being put there. */
  tripState?: 'idle' | 'saving' | 'added'
  onAddToTrip?: () => void
  /** What the button says; "Choose and pick a hotel" when a stay follows. */
  addLabel?: string
}) {
  const conditions = offer.conditions
  return (
    <article className={`flight-row${compared ? ' flight-row--selected' : ''}`}>
      <div className="flight-row__slices">
        {offer.slices.map((slice, index) => (
          <SliceLine key={index} slice={slice} showDay={offer.slices.length > 1} />
        ))}
      </div>

      <div className="flight-row__carrier">
        <h3 className="flight-row__name">
          <Link to={detailHref}>{offer.airlineName}</Link>
        </h3>
        <p className="flight-row__numbers">{flightNumbers(offer)}</p>
        {conditions && conditions.checkedBags === 0 ? <Badge tone="muted">Cabin bag only</Badge> : null}
        {conditions && conditions.checkedBags > 0 ? (
          <Badge tone="success">
            {conditions.checkedBags} checked bag{conditions.checkedBags === 1 ? '' : 's'}
          </Badge>
        ) : null}
      </div>

      <p className="flight-row__price">
        {money(offer.pricePerPassenger, offer.currency)}
        <span className="flight-row__per">per passenger</span>
      </p>

      <div className="flight-row__actions">
        {onAddToTrip ? (
          <button
            type="button"
            className="btn btn--accent btn--sm flight-row__add"
            disabled={tripState !== 'idle'}
            onClick={onAddToTrip}
          >
            {tripState === 'added' ? 'In My trips' : tripState === 'saving' ? 'Adding…' : addLabel}
          </button>
        ) : null}
        <Link to={detailHref} className="btn btn--secondary btn--sm">
          View
        </Link>
        <label className="choice">
          <input
            type="checkbox"
            checked={compared}
            disabled={!compared && compareDisabled}
            onChange={(event) => onCompareChange(event.target.checked)}
          />
          <span>Compare</span>
        </label>
      </div>
    </article>
  )
}
