import { useState } from 'react'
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
  RatingSummary,
  Skeleton,
  Stars,
  Tabs,
  useToast,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, getHotelOffers, type RoomOffer } from '../../api/hotels'
import { defaultStay, nightsBetween } from './hotel-search-params'

const TABS = [
  { id: 'rooms', label: 'Rooms' },
  { id: 'amenities', label: 'Amenities' },
  { id: 'reviews', label: 'Reviews' },
  { id: 'recommended', label: 'Recommended' },
]

function formatDeadline(value?: string | null): string | null {
  if (!value) return null
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })
}

function RoomRow({ room, nights }: { room: RoomOffer; nights: number }) {
  const { showToast } = useToast()
  const deadline = formatDeadline(room.freeCancellationUntil)

  return (
    <article className="room-row">
      <div>
        <h3 className="room-row__name">{room.roomName}</h3>
        <p className="room-row__meta">
          <Badge tone="neutral">{BOARD_TYPE_LABELS[room.boardType]}</Badge>
          {room.maxOccupancy ? <span>up to {room.maxOccupancy} guests</span> : null}
          {room.refundable ? (
            <Badge tone="success">Free cancellation{deadline ? ` until ${deadline}` : ''}</Badge>
          ) : (
            <Badge tone="warning">Non-refundable</Badge>
          )}
        </p>
      </div>
      <div className="room-row__price">
        <PriceTag amount={room.totalAmount} currency={room.currency} unit={`total, ${nights} night${nights === 1 ? '' : 's'}`} />
        <span className="room-row__nightly">
          <PriceTag amount={room.nightlyAmount} currency={room.currency} unit="per night" />
        </span>
        <Button
          size="sm"
          onClick={() =>
            showToast(
              'Booking arrives with the booking pages (WBS-6.2). The offer id is already passed through.',
              'info',
            )
          }
        >
          Select room
        </Button>
      </div>
    </article>
  )
}

/**
 * Hotel detail with its room options (FR-15, UC-06 step 6, Figure 6).
 *
 * The stay comes from the query string, because availability and prices only
 * mean something for specific dates; opening the page without dates falls back
 * to the same default stay the search page uses.
 */
export function HotelDetailPage() {
  const { source = '', externalId = '' } = useParams()
  const [searchParams] = useSearchParams()
  const [tab, setTab] = useState('rooms')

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

  return (
    <>
      <PageHeader
        title={hotel.name}
        subtitle={[hotel.address, hotel.city, hotel.countryCode].filter(Boolean).join(', ')}
        actions={<Link to="/hotels" className="btn btn--secondary btn--sm">Back to search</Link>}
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
        <div className="hotel-detail__media">
          {hotel.mainPhotoUrl ? (
            <img src={hotel.mainPhotoUrl} alt={`${hotel.name} photo`} />
          ) : (
            <span className="hotel-row__no-photo">No photo</span>
          )}
        </div>

        <Card
          header={
            <>
              {hotel.stars ? <Stars value={hotel.stars} label={`${hotel.stars} star hotel`} /> : null}
              <span className="hotel-detail__stay">
                {checkIn} → {checkOut} · {nights} night{nights === 1 ? '' : 's'} · {adults} adult
                {adults === 1 ? '' : 's'} · {rooms} room{rooms === 1 ? '' : 's'}
              </span>
            </>
          }
        >
          <p>
            <RatingSummary
              average={hotel.ourRating?.average ?? null}
              count={hotel.ourRating?.count}
              source="ours"
            />
          </p>
          {hotel.providerRating ? (
            <p className="field__hint">
              Provider score {hotel.providerRating.toFixed(1)}
              {hotel.providerReviewCount ? ` from ${hotel.providerReviewCount} reviews` : ''} — this is
              the provider&apos;s own number, not ours.
            </p>
          ) : null}
          {hotel.rooms.length > 0 ? (
            <p style={{ marginTop: 'var(--space-3)' }}>
              From{' '}
              <PriceTag
                amount={hotel.rooms[0].nightlyAmount}
                currency={hotel.rooms[0].currency}
                unit="per night"
              />
            </p>
          ) : null}
        </Card>
      </div>

      <Tabs items={TABS} active={tab} onChange={setTab} label="Hotel sections" />

      {tab === 'rooms' ? (
        <section id="panel-rooms" role="tabpanel" aria-labelledby="tab-rooms">
          {hotel.rooms.length === 0 ? (
            <EmptyState title="No room option is available for these dates" />
          ) : (
            <ul className="room-list" aria-label="Room options">
              {hotel.rooms.map((room) => (
                <li key={room.offerId}>
                  <RoomRow room={room} nights={nights} />
                </li>
              ))}
            </ul>
          )}
        </section>
      ) : null}

      {tab === 'amenities' ? (
        <section id="panel-amenities" role="tabpanel" aria-labelledby="tab-amenities">
          {hotel.amenities.length === 0 ? (
            <EmptyState
              title="The provider did not report amenities for this hotel"
              description="Only amenity codes we can map are shown; the rest are ignored rather than guessed."
            />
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
      ) : null}

      {tab === 'reviews' ? (
        <section id="panel-reviews" role="tabpanel" aria-labelledby="tab-reviews">
          <ModulePlaceholder
            wbs="WBS-12.2"
            owner="Mehmet Berkay Balcı"
            title="Reviews and the average rating"
            description="This slot holds the review list, the average of our own published reviews and the review form for a traveller with a completed booking (FR-55 to FR-57)."
            nextSteps={[
              'Our average is already rendered by RatingSummary with source="ours"',
              'The provider score stays a separate, separately labelled number',
            ]}
          />
        </section>
      ) : null}

      {tab === 'recommended' ? (
        <section id="panel-recommended" role="tabpanel" aria-labelledby="tab-recommended">
          <ModulePlaceholder
            wbs="WBS-9.1"
            owner="Deniz Sipahi"
            title="Recommended for you"
            description="This slot holds the recommended-for-you component on the hotel page (FR-45), ranked by cosine similarity between the hotel feature vector and the user's preferences."
          />
        </section>
      ) : null}
    </>
  )
}
