import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { Badge, Button, Card, EmptyState, ErrorMessage, Skeleton } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { getFlightOffer, type FlightOffer } from '../../api/flights'
import { SliceLine } from './FlightRow'
import {
  formatDuration,
  localDay,
  localTime,
  minutesLeft,
  money,
  passengerLabel,
  stopsLabel,
} from './flight-format'
import { backToResultsHref, readPassengers } from './flight-search-params'
import { PayChoiceDialog } from './PayChoiceDialog'
import { useChooseFlight } from './use-choose-flight'

/**
 * Offers are held by the provider for about 30 minutes (Duffel `expires_at`).
 * This shows what is left and turns into a warning when it has run out, so
 * nobody goes on to book a fare that no longer exists.
 */
export function ExpiryBadge({ expiresAt }: { expiresAt: string | null }) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000)
    return () => window.clearInterval(timer)
  }, [])

  const left = minutesLeft(expiresAt, now)
  if (left === null) return null
  if (left === 0) return <Badge tone="danger">Offer expired. Search again for a current fare.</Badge>
  return <Badge tone={left <= 5 ? 'warning' : 'info'}>Fare held for {left} min</Badge>
}

function yesNo(value: boolean | null, penalty: number | null, currency: string): string {
  if (value === null) return 'not stated by the airline'
  if (!value) return 'not allowed'
  if (penalty === null || penalty === 0) return 'allowed, free of charge'
  return `allowed, fee ${money(penalty, currency, 2)}`
}

/**
 * Detail of one flight offer (FR-08, design screens 03 and 07): the price for
 * everyone travelling, every segment with its airport-local times, baggage and
 * change/refund conditions, and the time the fare is still held.
 *
 * The offer is fetched with the passengers the result list was priced for, so
 * the amount here is the amount the traveller clicked.
 */
export function FlightDetailPage() {
  const { offerId = '' } = useParams()
  const [searchParams] = useSearchParams()
  const passengers = readPassengers(searchParams)
  const { choose, choosing, booked } = useChooseFlight(passengers)
  const backHref = backToResultsHref(searchParams)

  const result = useAsync(() => getFlightOffer(offerId, passengers), [offerId, searchParams.toString()], {
    enabled: offerId !== '',
  })

  if (result.loading) {
    return (
      <>
        <h1>Flight offer</h1>
        <Skeleton lines={8} height={18} />
      </>
    )
  }

  if (result.error || !result.data) {
    return (
      <>
        <h1>Flight offer</h1>
        <ErrorMessage
          message={result.error ?? 'This offer could not be found. It may have expired.'}
          onRetry={result.reload}
        />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to={backHref}>Back to flight results</Link>
        </p>
      </>
    )
  }

  const offer: FlightOffer = result.data
  const conditions = offer.conditions
  const travellers = passengers.adults + passengers.children + passengers.infants

  if (offer.slices.length === 0) {
    return (
      <EmptyState title="This offer has no flights" action={<Link to={backHref}>Back to flight results</Link>} />
    )
  }

  return (
    <>
      <p className="breadcrumb">
        <Link className="btn btn--secondary btn--sm back-btn" to={backHref}>
          Back to flight results
        </Link>
      </p>
      <h1>{offer.airlineName}</h1>
      <p className="hotel-head__meta">
        <span>
          {offer.slices[0].originCode} → {offer.slices[0].destinationCode}
        </span>
        <span>{passengerLabel(passengers.adults, passengers.children, passengers.infants)}</span>
        <span>{formatDuration(offer.totalDurationMinutes)} in total</span>
        <ExpiryBadge expiresAt={offer.expiresAt} />
        {offer.source === 'MOCK' ? <Badge tone="warning">Saved example fare</Badge> : null}
      </p>

      <div className="flight-detail">
        <div>
          {offer.slices.map((slice, index) => (
            <Card key={index}>
              <h2 className="flight-detail__heading">
                {index === 0 ? 'Outbound' : 'Return'} · {localDay(slice.departingAtLocal)}
              </h2>
              <SliceLine slice={slice} />
              <ol className="flight-segments">
                {slice.segments.map((segment, segmentIndex) => (
                  <li key={segmentIndex} className="flight-segments__item">
                    <strong>
                      {segment.carrierName} {segment.carrierCode} {segment.flightNumber}
                    </strong>
                    <span>
                      {localTime(segment.departingAtLocal)} {segment.originCode} →{' '}
                      {localTime(segment.arrivingAtLocal)} {segment.destinationCode}
                    </span>
                    <span className="field__hint">
                      {segment.aircraft ? `${segment.aircraft} · ` : ''}
                      times are local to each airport
                    </span>
                  </li>
                ))}
              </ol>
              <p className="field__hint">
                {stopsLabel(slice.stops, slice.stopAirports)} · {formatDuration(slice.durationMinutes)}
              </p>
            </Card>
          ))}

          <Card>
            <h2 className="flight-detail__heading">Baggage and conditions</h2>
            {conditions ? (
              <dl className="flight-conditions">
                <dt>Cabin bag</dt>
                <dd>{conditions.carryOnBags > 0 ? `${conditions.carryOnBags} included` : 'not included'}</dd>
                <dt>Checked bag</dt>
                <dd>{conditions.checkedBags > 0 ? `${conditions.checkedBags} included` : 'not included'}</dd>
                <dt>Changes</dt>
                <dd>{yesNo(conditions.changeAllowed, conditions.changePenalty, offer.currency)}</dd>
                <dt>Refund</dt>
                <dd>{yesNo(conditions.refundAllowed, conditions.refundPenalty, offer.currency)}</dd>
              </dl>
            ) : (
              <p>The airline has not published conditions for this fare.</p>
            )}
          </Card>
        </div>

        <aside className="booking-rail" aria-label="Price">
          <h2 className="flight-detail__heading">Price</h2>
          <p className="flight-row__price" style={{ textAlign: 'left' }}>
            {money(offer.totalAmount, offer.currency, 2)}
            <span className="flight-row__per">
              total for {travellers} passenger{travellers === 1 ? '' : 's'}, taxes included
            </span>
          </p>
          <p className="field__hint">
            About {money(offer.pricePerPassenger, offer.currency, 2)} per passenger on average.
          </p>
          <Button variant="accent" block loading={choosing === offer.offerId} onClick={() => choose(offer)}>
            Choose this flight
          </Button>
        </aside>
      </div>
      <PayChoiceDialog booking={booked} />
    </>
  )
}
