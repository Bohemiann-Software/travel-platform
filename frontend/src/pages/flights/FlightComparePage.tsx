import { useMemo } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Badge, Button, EmptyState, ErrorMessage, PriceTag, Skeleton } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { getFlightOffer, type FlightOffer } from '../../api/flights'
import { formatDuration, localDay, localTime, money, shortName, stopsLabel } from './flight-format'
import { backToResultsHref, parseCompareIds, readPassengers } from './flight-search-params'
import { PayChoiceDialog } from './PayChoiceDialog'
import { useChooseFlight } from './use-choose-flight'

/** "allowed", "allowed · free" or "allowed · fee €50": what a change or a refund costs, as far as the airline says. */
function allowance(allowed: boolean | null | undefined, penalty: number | null | undefined, currency: string, yes: string, no: string) {
  if (allowed == null) return 'not stated'
  if (!allowed) return no
  if (penalty == null) return yes
  return penalty === 0 ? `${yes} · free` : `${yes} · fee ${money(penalty, currency)}`
}

/**
 * Side-by-side comparison of up to three offers (FR-09, design screen 07).
 * The offers and the passengers travel in the URL, so the comparison can be
 * shared. Each row highlights the better value: cheaper, faster, fewer stops,
 * more baggage.
 */
export function FlightComparePage() {
  const [searchParams] = useSearchParams()
  const ids = useMemo(() => parseCompareIds(searchParams), [searchParams])
  const passengers = readPassengers(searchParams)
  const backHref = backToResultsHref(searchParams)
  const { choose, choosing, booked } = useChooseFlight(passengers)

  const result = useAsync(
    () => Promise.all(ids.map((id) => getFlightOffer(id, passengers))),
    [searchParams.toString()],
    { enabled: ids.length >= 2 },
  )

  if (ids.length < 2) {
    return (
      <>
        <h1>Compare flights</h1>
        <EmptyState
          title="Pick at least two flights to compare"
          description="Tick Compare on the result list, then choose Compare side by side."
          action={<Link to={backHref}>Back to flight results</Link>}
        />
      </>
    )
  }

  if (result.loading) {
    return (
      <>
        <h1>Compare flights</h1>
        <Skeleton lines={8} height={18} />
      </>
    )
  }

  if (result.error) {
    return (
      <>
        <h1>Compare flights</h1>
        <ErrorMessage message={result.error} onRetry={result.reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to={backHref}>Back to flight results</Link>
        </p>
      </>
    )
  }

  const offers: FlightOffer[] = result.data ?? []
  const price = offers.map((offer) => offer.pricePerPassenger)
  const duration = offers.map((offer) => offer.totalDurationMinutes)
  const stops = offers.map((offer) => offer.stops)
  const checked = offers.map((offer) => offer.conditions?.checkedBags ?? 0)
  const refundable = offers.map((offer) => offer.conditions?.refundAllowed === true)

  const lowest = (values: number[]) => Math.min(...values)
  const allSame = (values: number[]) => values.every((value) => value === values[0])

  const rows: {
    label: string
    render: (offer: FlightOffer) => React.ReactNode
    better: (index: number) => boolean
  }[] = [
    {
      label: 'Departs',
      render: (offer) =>
        `${localDay(offer.slices[0].departingAtLocal)} · ${localTime(offer.slices[0].departingAtLocal)} ${offer.slices[0].originCode}`,
      better: () => false,
    },
    {
      label: 'Arrives',
      render: (offer) =>
        `${localDay(offer.slices[0].arrivingAtLocal)} · ${localTime(offer.slices[0].arrivingAtLocal)} ${offer.slices[0].destinationCode}`,
      better: () => false,
    },
    {
      label: 'Travel time',
      render: (offer) => formatDuration(offer.totalDurationMinutes),
      better: (index) => !allSame(duration) && duration[index] === lowest(duration),
    },
    {
      label: 'Stops',
      render: (offer) => stopsLabel(offer.stops, offer.slices[0].stopAirports),
      better: (index) => !allSame(stops) && stops[index] === lowest(stops),
    },
    {
      label: 'Carrier',
      render: (offer) => `${offer.airlineName} · ${shortName(offer)}`,
      better: () => false,
    },
    {
      label: 'Cabin bag',
      render: (offer) =>
        (offer.conditions?.carryOnBags ?? 0) > 0 ? `${offer.conditions?.carryOnBags} included` : 'not included',
      better: () => false,
    },
    {
      label: 'Checked bag',
      render: (offer) =>
        (offer.conditions?.checkedBags ?? 0) > 0 ? `${offer.conditions?.checkedBags} included` : 'not included',
      better: (index) => !allSame(checked) && checked[index] === Math.max(...checked),
    },
    {
      label: 'Changes',
      render: (offer) =>
        allowance(offer.conditions?.changeAllowed, offer.conditions?.changePenalty, offer.currency, 'allowed', 'not allowed'),
      better: () => false,
    },
    {
      label: 'Refund',
      render: (offer) =>
        allowance(offer.conditions?.refundAllowed, offer.conditions?.refundPenalty, offer.currency, 'refundable', 'not refundable'),
      better: (index) => refundable.some((value) => !value) && refundable[index],
    },
    {
      label: 'Fare per passenger',
      render: (offer) => <PriceTag amount={offer.pricePerPassenger} currency={offer.currency} />,
      better: (index) => !allSame(price) && price[index] === lowest(price),
    },
  ]

  return (
    <>
      <p className="breadcrumb">
        <Link className="btn btn--secondary btn--sm back-btn" to={backHref}>
          Back to flight results
        </Link>
      </p>
      <h1>Compare flights</h1>
      <p className="hotel-head__meta">
        <span>Highlighted cells are the better value in that row.</span>
        {offers.some((offer) => offer.source === 'MOCK') ? (
          <Badge tone="warning">Includes saved example fares</Badge>
        ) : null}
      </p>

      <div className="compare-wrap">
        <table className="compare-table">
          <caption className="visually-hidden">Comparison of the chosen flights</caption>
          <thead>
            <tr>
              <th scope="col">
                <span className="visually-hidden">Detail</span>
              </th>
              {offers.map((offer, index) => (
                <th key={offer.offerId} scope="col" className="compare-head">
                  <span className="compare-head__badges">
                    {!allSame(price) && price[index] === lowest(price) ? <Badge tone="success">Cheapest</Badge> : null}
                    {!allSame(duration) && duration[index] === lowest(duration) ? <Badge tone="info">Fastest</Badge> : null}
                  </span>
                  <span className="compare-head__name">{offer.airlineName}</span>
                  <span className="compare-head__meta">
                    Option {index + 1} · {shortName(offer)}
                  </span>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.label}>
                <th scope="row">{row.label}</th>
                {offers.map((offer, index) => (
                  <td key={offer.offerId} className={row.better(index) ? 'is-better' : undefined}>
                    {row.render(offer)}
                  </td>
                ))}
              </tr>
            ))}
            <tr className="compare-table__choose">
              <th scope="row">
                <span className="visually-hidden">Choose</span>
              </th>
              {offers.map((offer, index) => (
                <td key={offer.offerId}>
                  <Button
                    variant={index === 0 ? 'accent' : 'secondary'}
                    block
                    loading={choosing === offer.offerId}
                    disabled={choosing !== null && choosing !== offer.offerId}
                    onClick={() => choose(offer)}
                  >
                    Choose {shortName(offer)} · {money(offer.pricePerPassenger, offer.currency)}
                  </Button>
                </td>
              ))}
            </tr>
          </tbody>
        </table>
      </div>
      <PayChoiceDialog booking={booked} />
    </>
  )
}
