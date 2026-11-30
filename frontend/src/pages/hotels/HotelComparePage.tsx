import { useMemo } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Button, EmptyState, ErrorMessage, PriceTag, Skeleton, useToast } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { BOARD_TYPE_LABELS, getHotelOffers, type HotelDetail } from '../../api/hotels'
import { defaultStay, nightsBetween, parseCompareIds } from './hotel-search-params'

/** The cheapest room of a stay is the one the comparison is about. */
function cheapest(hotel: HotelDetail) {
  return hotel.rooms[0]
}

/**
 * Side-by-side comparison of the chosen stays (FR-12, screen "Compare hotels"
 * of the design flow).
 *
 * The chosen stays and the dates travel in the URL, so the comparison can be
 * sent to the person you are travelling with. Each row highlights the better
 * value, which is what the flow shows: cheaper price, higher rating, longer
 * free cancellation.
 */
export function HotelComparePage() {
  const [searchParams] = useSearchParams()
  const { showToast } = useToast()

  const stay = defaultStay()
  const checkIn = searchParams.get('checkIn') || stay.checkIn
  const checkOut = searchParams.get('checkOut') || stay.checkOut
  const adults = Number(searchParams.get('adults') ?? 2) || 2
  const rooms = Number(searchParams.get('rooms') ?? 1) || 1
  const currency = searchParams.get('currency') ?? 'EUR'
  const city = searchParams.get('city') ?? ''
  const pairs = useMemo(() => parseCompareIds(searchParams), [searchParams])

  const result = useAsync(
    () =>
      Promise.all(
        pairs.map((pair) =>
          getHotelOffers(pair.source, pair.externalId, {
            checkIn,
            checkOut,
            adults,
            rooms,
            currency,
          }),
        ),
      ),
    [searchParams.toString()],
    { enabled: pairs.length >= 2 },
  )

  const hotels = result.data ?? []
  const nights = hotels[0]?.nights ?? nightsBetween(checkIn, checkOut)
  const backHref = `/hotels?city=${encodeURIComponent(city)}&checkIn=${checkIn}&checkOut=${checkOut}&adults=${adults}&rooms=${rooms}&currency=${currency}`

  if (pairs.length < 2) {
    return (
      <>
        <h1>Compare stays</h1>
        <EmptyState
          title="Pick at least two stays to compare"
          description="Tick Compare on the result list, then choose Compare side by side."
          action={<Link to={backHref}>Back to hotel results</Link>}
        />
      </>
    )
  }

  if (result.loading) {
    return (
      <>
        <h1>Compare stays</h1>
        <Skeleton lines={8} height={18} />
      </>
    )
  }

  if (result.error) {
    return (
      <>
        <h1>Compare stays</h1>
        <ErrorMessage message={result.error} onRetry={result.reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to={backHref}>Back to hotel results</Link>
        </p>
      </>
    )
  }

  const nightly = hotels.map((hotel) => cheapest(hotel)?.nightlyAmount ?? Number.POSITIVE_INFINITY)
  const total = hotels.map((hotel) => cheapest(hotel)?.totalAmount ?? Number.POSITIVE_INFINITY)
  const rating = hotels.map(
    (hotel) => hotel.ourRating?.average ?? (hotel.providerRating ? hotel.providerRating / 2 : -1),
  )
  const refundable = hotels.map((hotel) => (cheapest(hotel)?.refundable ? 1 : 0))

  const bestLow = (values: number[]) => Math.min(...values)
  const bestHigh = (values: number[]) => Math.max(...values)

  const rows: { label: string; render: (hotel: HotelDetail, index: number) => React.ReactNode; better: (index: number) => boolean }[] = [
    {
      label: 'Price per night',
      render: (hotel) => {
        const room = cheapest(hotel)
        return room ? <PriceTag amount={room.nightlyAmount} currency={room.currency} /> : '—'
      },
      better: (index) => nightly[index] === bestLow(nightly),
    },
    {
      label: `Total for ${nights} night${nights === 1 ? '' : 's'}`,
      render: (hotel) => {
        const room = cheapest(hotel)
        return room ? <PriceTag amount={room.totalAmount} currency={room.currency} /> : '—'
      },
      better: (index) => total[index] === bestLow(total),
    },
    {
      label: 'Rating',
      render: (hotel) =>
        hotel.ourRating?.average !== null && hotel.ourRating?.average !== undefined
          ? `${hotel.ourRating.average.toFixed(1)} from ${hotel.ourRating.count} of our reviews`
          : hotel.providerRating
            ? `${hotel.providerRating.toFixed(1)} external score`
            : 'not rated',
      better: (index) => rating[index] === bestHigh(rating) && rating[index] >= 0,
    },
    {
      label: 'Location',
      render: (hotel) => [hotel.address, hotel.city].filter(Boolean).join(' · ') || '—',
      better: () => false,
    },
    {
      label: 'Room',
      render: (hotel) => cheapest(hotel)?.roomName ?? '—',
      better: () => false,
    },
    {
      label: 'Board',
      render: (hotel) => {
        const room = cheapest(hotel)
        return room ? BOARD_TYPE_LABELS[room.boardType] : '—'
      },
      better: () => false,
    },
    {
      label: 'Free cancellation',
      render: (hotel) => (cheapest(hotel)?.refundable ? 'Yes' : 'No'),
      better: (index) => refundable[index] === 1 && bestHigh(refundable) === 1,
    },
    {
      label: 'Stars',
      render: (hotel) => (hotel.stars ? `${hotel.stars}` : 'not stated'),
      better: () => false,
    },
  ]

  return (
    <>
      <p className="breadcrumb">
        <Link to={backHref}>Back to hotel results</Link>
      </p>
      <h1>Compare stays</h1>
      <p className="hotel-head__meta">
        {city ? <span>{city}</span> : null}
        <span>
          {checkIn} – {checkOut} · {nights} night{nights === 1 ? '' : 's'} · {adults} adult
          {adults === 1 ? '' : 's'}
        </span>
        <span>Highlighted cells are the better value in that row.</span>
      </p>

      <div className="table-wrap">
        <table className="table">
          <caption className="visually-hidden">Comparison of the chosen stays</caption>
          <thead>
            <tr>
              <th scope="col">Detail</th>
              {hotels.map((hotel) => (
                <th key={hotel.externalId} scope="col">
                  {hotel.name}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.label}>
                <th scope="row">{row.label}</th>
                {hotels.map((hotel, index) => (
                  <td
                    key={hotel.externalId}
                    data-label={row.label}
                    className={row.better(index) ? 'is-better' : undefined}
                  >
                    {row.render(hotel, index)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div style={{ display: 'flex', gap: 'var(--space-3)', marginTop: 'var(--space-5)', flexWrap: 'wrap' }}>
        {hotels.map((hotel, index) => {
          const room = cheapest(hotel)
          return (
            <Button
              key={hotel.externalId}
              variant={index === 0 ? 'accent' : 'secondary'}
              onClick={() =>
                showToast(
                  `Booking starts with the booking pages (WBS-6.2). ${hotel.name} offer is carried through.`,
                  'info',
                )
              }
            >
              Book {hotel.name}
              {room ? ` · ${room.totalAmount} ${room.currency}` : ''}
            </Button>
          )
        })}
      </div>
    </>
  )
}
