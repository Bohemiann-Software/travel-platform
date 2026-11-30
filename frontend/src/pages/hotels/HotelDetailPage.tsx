import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorMessage,
  ModulePlaceholder,
  PageHeader,
  PriceTag,
  Skeleton,
  Stars,
  Table,
  useToast,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, getHotelOffers, type RoomOffer } from '../../api/hotels'
import { defaultStay, nightsBetween } from './hotel-search-params'

function formatDeadline(value?: string | null): string | null {
  if (!value) return null
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleDateString(undefined, { dateStyle: 'medium' })
}

/**
 * Hotel detail with its room options, reviews and recommendations
 * (FR-15, UC-06; screen UI-04 of the Requirements Analysis Report).
 *
 * The layout follows UI-04: room options as a table, the reviews block under
 * it and the recommendations as a side panel. Reviews (WBS-12.2) and
 * recommendations (WBS-9.1) belong to other members, so their place is held
 * open rather than filled with something that would have to be thrown away.
 *
 * The stay comes from the query string, because availability and prices only
 * mean something for specific dates; opening the page without dates falls back
 * to the same default stay the search page uses.
 */
export function HotelDetailPage() {
  const { source = '', externalId = '' } = useParams()
  const [searchParams] = useSearchParams()
  const { showToast } = useToast()

  const stay = defaultStay()
  const checkIn = searchParams.get('checkIn') || stay.checkIn
  const checkOut = searchParams.get('checkOut') || stay.checkOut
  const adults = Number(searchParams.get('adults') ?? 2) || 2
  const rooms = Number(searchParams.get('rooms') ?? 1) || 1
  const currency = searchParams.get('currency') ?? 'EUR'

  const detail = useAsync(
    () => getHotelOffers(source, externalId, { checkIn, checkOut, adults, rooms, currency }),
    [source, externalId, checkIn, checkOut, adults, rooms, currency],
  )

  const nights = detail.data?.nights ?? nightsBetween(checkIn, checkOut)
  const hotel = detail.data

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Hotel" subtitle="Loading room options…" />
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  if (detail.error) {
    return (
      <>
        <PageHeader title="Hotel" />
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          <Link to="/hotels">Back to hotel search</Link>
        </p>
      </>
    )
  }

  if (!hotel) {
    return (
      <>
        <PageHeader title="Hotel" />
        <EmptyState
          title="This hotel has no availability for the selected dates"
          description="Try a different stay."
          action={<Link to="/hotels">Back to hotel search</Link>}
        />
      </>
    )
  }

  const ourAverage = hotel.ourRating?.average ?? null

  return (
    <>
      <PageHeader
        title={`${hotel.name}${hotel.city ? ` (${hotel.city})` : ''}`}
        subtitle={[hotel.address, hotel.countryCode].filter(Boolean).join(', ')}
        actions={
          <Link to="/hotels" className="btn btn--secondary btn--sm">
            Back to search
          </Link>
        }
      />

      {hotel.fallbackData ? (
        <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
          <span>
            The hotel provider could not be reached, so these are saved example offers, not live
            availability.
          </span>
        </div>
      ) : null}

      <div className="hotel-detail">
        <div className="hotel-detail__main">
          <section aria-labelledby="room-options">
            <h2 id="room-options">Room options</h2>
            <p className="field__hint">
              {checkIn} to {checkOut} · {nights} night{nights === 1 ? '' : 's'} · {adults} adult
              {adults === 1 ? '' : 's'} · {rooms} room{rooms === 1 ? '' : 's'}
              {hotel.stars ? (
                <>
                  {' · '}
                  <Stars value={hotel.stars} label={`${hotel.stars} star hotel`} />
                </>
              ) : null}
            </p>

            <Table<RoomOffer>
              caption={`Room options at ${hotel.name}`}
              rows={hotel.rooms}
              keyOf={(room) => room.offerId}
              emptyTitle="No room option is available for these dates"
              columns={[
                { key: 'room', header: 'Room', render: (room) => room.roomName },
                {
                  key: 'board',
                  header: 'Board',
                  render: (room) => BOARD_TYPE_LABELS[room.boardType],
                },
                {
                  key: 'cancellation',
                  header: 'Cancellation',
                  render: (room) => {
                    const deadline = formatDeadline(room.freeCancellationUntil)
                    return room.refundable ? (
                      <Badge tone="success">
                        Refundable{deadline ? ` until ${deadline}` : ''}
                      </Badge>
                    ) : (
                      <Badge tone="warning">Non-refundable</Badge>
                    )
                  },
                },
                {
                  key: 'price',
                  header: 'Price',
                  render: (room) => (
                    <>
                      <PriceTag
                        amount={room.totalAmount}
                        currency={room.currency}
                        unit={`total, ${nights} night${nights === 1 ? '' : 's'}`}
                      />
                      <span className="room-row__nightly">
                        <PriceTag
                          amount={room.nightlyAmount}
                          currency={room.currency}
                          unit="per night"
                        />
                      </span>
                    </>
                  ),
                },
                {
                  key: 'book',
                  header: 'Book',
                  render: (room) => (
                    <Button
                      size="sm"
                      onClick={() =>
                        showToast(
                          `Booking starts with the booking pages (WBS-6.2). Offer ${room.offerId.slice(0, 12)}… is carried through.`,
                          'info',
                        )
                      }
                    >
                      Book
                    </Button>
                  ),
                },
              ]}
            />
          </section>

          <section aria-labelledby="hotel-amenities" style={{ marginTop: 'var(--space-5)' }}>
            <h2 id="hotel-amenities">Amenities</h2>
            {hotel.amenities.length === 0 ? (
              <p className="field__hint">
                The provider did not report amenities we can map. Codes without a match are ignored
                rather than guessed.
              </p>
            ) : (
              <p className="hotel-row__amenities">
                {hotel.amenities.map((code) => (
                  <Badge key={code} tone="muted">
                    {AMENITY_LABELS[code as keyof typeof AMENITY_LABELS] ?? code}
                  </Badge>
                ))}
              </p>
            )}
          </section>

          <section aria-labelledby="hotel-reviews" style={{ marginTop: 'var(--space-5)' }}>
            <h2 id="hotel-reviews">
              Reviews{' '}
              <Badge tone="success">
                Our travelers:{' '}
                {ourAverage === null ? 'no reviews yet' : `${ourAverage.toFixed(1)} / 5 (${hotel.ourRating.count})`}
              </Badge>{' '}
              {hotel.providerRating ? (
                <Badge tone="info">External: {hotel.providerRating.toFixed(1)}</Badge>
              ) : null}
            </h2>
            <ModulePlaceholder
              wbs="WBS-12.2"
              owner="Mehmet Berkay Balcı"
              title="Review list and review form"
              description="Screen UI-04 of the Requirements Analysis Report: the published reviews, our own average and the review form, which appears only for a traveller with a completed booking (FR-55 to FR-57)."
              nextSteps={[
                'The two rating chips above are already in place and stay separate',
                'The hotel is addressed by source and externalId, as in the URL of this page',
              ]}
            />
          </section>
        </div>

        <aside className="hotel-detail__rail" aria-labelledby="recommended">
          <Card header={<h2 id="recommended">Recommended for you</h2>}>
            <ModulePlaceholder
              wbs="WBS-9.1"
              owner="Deniz Sipahi"
              title="Recommendations"
              description="Screen UI-04: hotels and packages ranked for this traveller by cosine similarity, each with its match score (FR-45)."
            />
          </Card>
        </aside>
      </div>
    </>
  )
}
