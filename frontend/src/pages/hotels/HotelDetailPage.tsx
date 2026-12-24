import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  Badge,
  Button,
  DateInput,
  EmptyState,
  ErrorMessage,
  FormField,
  NumberStepper,
  PageHeader,
  PriceTag,
  Select,
  Skeleton,
  useToast,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { useAuth } from '../../auth/auth-context'
import { createBooking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import { AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, getHotelOffers, type RoomOffer } from '../../api/hotels'
import { ReviewSection } from '../reviews/ReviewSection'
import { Recommendations } from '../recommendations/Recommendations'
import { StopsMap, type Stop } from '../../components/map/StopsMap'
import { airportOfCity, countryOfCity } from '../flights/airport-coordinates'
import { todayInIstanbul } from '../home/trip-week'
import { localToday } from '../../lib/dates'
import { defaultStay, nightsBetween } from './hotel-search-params'
import { chooseHotel } from '../plan/plan-store'
import { HotelGallery } from './HotelGallery'

function formatDate(iso: string): string {
  const date = new Date(iso)
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' })
}

function formatDeadline(value?: string | null): string | null {
  if (!value) return null
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })
}

/**
 * The provider reports distances in kilometres with one decimal. Below a
 * kilometre a traveller thinks in metres, so say it that way.
 */
function formatDistance(distanceKm?: number | null): string {
  if (distanceKm === null || distanceKm === undefined) return ''
  return distanceKm < 1
    ? `${Math.round(distanceKm * 1000)} m`
    : `${distanceKm.toFixed(1)} km`
}

interface Stay {
  checkIn: string
  checkOut: string
  adults: number
}

/** The dates and guests of the stay. A suggested hotel is opened without a search, so they are chosen here. */
function StayPicker({ stay, onChange }: { stay: Stay; onChange: (stay: Stay) => void }) {
  const [draft, setDraft] = useState(stay)
  const valid = draft.checkIn !== '' && draft.checkOut > draft.checkIn

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (valid) onChange(draft)
  }

  return (
    <form className="search-bar search-bar--centred-submit" aria-label="Your dates" onSubmit={submit}>
      <div className="search-bar__fields">
        <FormField id="stay-checkin" label="Check-in" required>
          <DateInput
            id="stay-checkin"
            value={draft.checkIn}
            min={todayInIstanbul()}
            onChange={(checkIn) => setDraft({ ...draft, checkIn })}
            required
          />
        </FormField>
        <FormField id="stay-checkout" label="Check-out" required>
          <DateInput
            id="stay-checkout"
            value={draft.checkOut}
            min={draft.checkIn}
            onChange={(checkOut) => setDraft({ ...draft, checkOut })}
            required
          />
        </FormField>
        <NumberStepper label="Adults" value={draft.adults} min={1} max={9} onChange={(adults) => setDraft({ ...draft, adults })} />
        <Button type="submit">Show rooms</Button>
      </div>
      {valid ? null : (
        <p className="field__error" role="alert">
          Check-out must be after check-in.
        </p>
      )}
    </form>
  )
}

/**
 * Hotel detail with its room options (FR-12, UC-06).
 *
 * The layout follows the design flow: photos, what the stay includes, the
 * rooms table for the chosen dates, the booking rail on the right that adds up
 * the stay, then reviews and similar stays.
 *
 * The stay comes from the query string, because availability and prices only
 * mean something for specific dates.
 */
export function HotelDetailPage() {
  const { source = '', externalId = '' } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const { showToast } = useToast()
  // the row number, because one provider offer id can cover several rates; the
  // first row is the cheapest, which is what the design flow shows on opening
  const [chosenIndex, setChosenIndex] = useState(0)
  const [booking, setBooking] = useState(false)
  const { isAuthenticated } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const stay = defaultStay()
  const checkIn = searchParams.get('checkIn') || stay.checkIn
  const checkOut = searchParams.get('checkOut') || stay.checkOut
  const adults = Number(searchParams.get('adults') ?? 2) || 2
  const rooms = Number(searchParams.get('rooms') ?? 1) || 1
  const currency = searchParams.get('currency') ?? 'EUR'

  // A finished stay (opened from My bookings) has no rooms to offer: the hotel is shown with the rooms of the next
  // dates and a note says so, instead of an error page.
  const detail = useAsync(
    async () => {
      try {
        return { offers: await getHotelOffers(source, externalId, { checkIn, checkOut, adults, rooms, currency }), moved: false }
      } catch (error) {
        const next = defaultStay()
        if (error instanceof ApiError && error.status === 404 && checkOut <= localToday()) {
          try {
            return { offers: await getHotelOffers(source, externalId, { ...next, adults, rooms, currency }), moved: true }
          } catch {
            // the hotel has no rooms on the next dates either: the first error is the one to show
          }
        }
        throw error
      }
    },
    [source, externalId, checkIn, checkOut, adults, rooms, currency],
  )

  const hotel = detail.data?.offers
  const moved = detail.data?.moved ?? false
  // the dates the rooms are for: the ones asked for, or the next ones when there were no rooms on those
  const shownIn = moved ? stay.checkIn : checkIn
  const shownOut = moved ? stay.checkOut : checkOut

  // "#reviews" (the Write a review link of My bookings) opens the page at the reviews, once the hotel is on screen
  useEffect(() => {
    if (hotel && location.hash === '#reviews') {
      document.getElementById('reviews')?.scrollIntoView?.({ behavior: 'smooth' })
    }
  }, [hotel, location.hash])

  const nights = hotel?.nights ?? nightsBetween(shownIn, shownOut)

  const stayPicker = (
    <StayPicker
      key={`${shownIn} ${shownOut} ${adults}`}
      stay={{ checkIn: shownIn, checkOut: shownOut, adults }}
      onChange={(next) => {
        const params = new URLSearchParams(searchParams)
        params.set('checkIn', next.checkIn)
        params.set('checkOut', next.checkOut)
        params.set('adults', String(next.adults))
        setChosenIndex(0)
        // the state holds the city of a suggested hotel, which the page needs when there are no rooms
        setSearchParams(params, { state: location.state })
      }}
    />
  )

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Stay" subtitle="Loading room options…" />
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  if (detail.error) {
    // a suggestion does not know the dates: send the traveller to the stays of its city that have rooms on them
    const from = location.state as { city?: string; country?: string } | null
    const dates = `checkIn=${checkIn}&checkOut=${checkOut}&adults=${adults}&rooms=${rooms}&currency=${currency}`
    const cityLink = from?.city
      ? `/hotels?city=${encodeURIComponent(from.city)}${from.country?.length === 2 ? `&countryCode=${from.country}` : ''}&${dates}`
      : null
    return (
      <>
        <PageHeader title="Stay" />
        {stayPicker}
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <p style={{ marginTop: 'var(--space-4)' }}>
          {cityLink ? (
            <>
              <Link to={cityLink}>See the stays in {from?.city} that are free on these dates</Link>
              {' · '}
            </>
          ) : null}
          <Link to={`/hotels?${dates}`}>Back to hotel results</Link>
        </p>
      </>
    )
  }

  if (!hotel) {
    return (
      <>
        <PageHeader title="Stay" />
        {stayPicker}
        <EmptyState
          title="This stay has no availability for the selected dates"
          description="Try a different stay."
          action={<Link to="/hotels">Back to hotel results</Link>}
        />
      </>
    )
  }

  const chosen: RoomOffer | undefined = hotel.rooms[chosenIndex] ?? hotel.rooms[0]
  const ourAverage = hotel.ourRating?.average ?? null
  // the provider gallery when there is one, otherwise the two photos a search returns
  const gallery =
    hotel.images && hotel.images.length > 0
      ? hotel.images
      : [hotel.mainPhotoUrl, hotel.thumbnailUrl]
          .filter((url): url is string => Boolean(url))
          .map((url) => ({ url, caption: null }))
  const landmarks = hotel.landmarks ?? []
  const nearest = landmarks[0]
  // the airport is only on the map when the traveller comes from a flight; a hotel-only search shows just the stay
  const airport = searchParams.get('from') === 'flight' ? airportOfCity(hotel.city ?? '') : null
  const stops: Stop[] =
    typeof hotel.latitude === 'number' && typeof hotel.longitude === 'number'
      ? [
          ...(airport
            ? [{ id: `airport-${airport.code}`, name: `${airport.code} airport`, lat: airport.lat, lon: airport.lon, tone: 'from' as const }]
            : []),
          { id: 'hotel', name: hotel.name, lat: hotel.latitude, lon: hotel.longitude, tone: 'to' as const },
        ]
      : []
  const backCountry = hotel.countryCode ?? countryOfCity(hotel.city ?? '')
  const plan = searchParams.get('plan')
  const searchBack = `/hotels?city=${encodeURIComponent(hotel.city ?? '')}${backCountry ? `&countryCode=${encodeURIComponent(backCountry)}` : ''}&checkIn=${shownIn}&checkOut=${shownOut}&adults=${adults}&rooms=${rooms}&currency=${currency}${plan ? `&plan=${encodeURIComponent(plan)}` : ''}`

  // while a trip is being planned the room joins it, to be paid together with the rest
  const choose = (room: RoomOffer) => {
    chooseHotel(
      {
        hotelId: hotel.hotelId,
        source: hotel.source,
        externalId: hotel.externalId,
        name: hotel.name,
        city: hotel.city,
        countryCode: hotel.countryCode,
        address: hotel.address,
        latitude: hotel.latitude,
        longitude: hotel.longitude,
        stars: hotel.stars,
        mainPhotoUrl: hotel.mainPhotoUrl,
        thumbnailUrl: hotel.thumbnailUrl,
        ourRating: hotel.ourRating,
        providerRating: hotel.providerRating,
        providerReviewCount: hotel.providerReviewCount,
        amenities: hotel.amenities,
        offer: room,
      },
      { checkIn: shownIn, checkOut: shownOut, adults, rooms },
    )
    navigate(plan === 'own' ? '/plan' : '/summary')
  }

  const book = async (room: RoomOffer) => {
    if (!isAuthenticated) {
      navigate(`/login?next=${encodeURIComponent(`${location.pathname}${location.search}`)}`)
      return
    }
    setBooking(true)
    try {
      const created = await createBooking({
        itemType: 'HOTEL',
        hotelId: hotel.hotelId,
        externalOfferId: room.offerId,
        travelerCount: adults,
        serviceStartDate: shownIn,
        serviceEndDate: shownOut,
        totalAmount: room.totalAmount,
        currency: room.currency,
        snapshotDetails: {
          hotelName: hotel.name,
          city: hotel.city ?? undefined,
          ...(typeof hotel.latitude === 'number' && typeof hotel.longitude === 'number' ? { latitude: hotel.latitude, longitude: hotel.longitude } : {}),
          ...(hotel.address ? { address: hotel.address } : {}),
          source: hotel.source,
          externalId: hotel.externalId,
          roomName: room.roomName,
          boardType: room.boardType,
          rooms,
          nights,
          nightlyAmount: room.nightlyAmount,
          refundable: room.refundable,
          freeCancellationUntil: room.freeCancellationUntil,
          fallbackData: hotel.fallbackData,
        },
      })
      navigate(`/checkout/${created.id}`)
    } catch (cause) {
      showToast(
        cause instanceof ApiError ? cause.message : 'The booking could not be created.',
        'error',
      )
      setBooking(false)
    }
  }

  return (
    <>
      <p className="breadcrumb">
        <Link to={searchBack}>Hotels in {hotel.city ?? 'this city'}</Link> / {hotel.name}
      </p>

      <h1>{hotel.name}</h1>
      <p className="hotel-head__meta">
        {hotel.address ? <span>{hotel.address}</span> : null}
        {nearest ? (
          <span>
            {formatDistance(nearest.distanceKm)} from {nearest.name}
          </span>
        ) : null}
        {hotel.stars ? <span>{hotel.stars} stars</span> : null}
        <span>
          {ourAverage === null
            ? 'No reviews from completed bookings yet'
            : `${ourAverage.toFixed(1)} from ${hotel.ourRating.count} reviews of completed bookings`}
        </span>
        {hotel.providerRating ? (
          <Badge tone="info">External score {hotel.providerRating.toFixed(1)}</Badge>
        ) : null}
      </p>

      {moved ? (
        <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
          <span>
            This stay ({formatDate(checkIn)} – {formatDate(checkOut)}) is over, so there are no rooms for it. These are
            the rooms for the next dates.
          </span>
        </div>
      ) : null}

      {hotel.fallbackData ? (
        <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
          <span>
            We could not load stays right now.
          </span>
        </div>
      ) : null}

      <HotelGallery hotelName={hotel.name} images={gallery} />

      {hotel.description ? (
        <section aria-labelledby="about" className="hotel-about">
          <h2 id="about">About this stay</h2>
          {hotel.description
            .split('\n')
            .filter((paragraph) => paragraph.trim() !== '')
            .map((paragraph) => (
              <p key={paragraph.slice(0, 40)}>{paragraph}</p>
            ))}
        </section>
      ) : null}

      {stops.length > 0 ? (
        <section aria-labelledby="where" className="hotel-where">
          <h2 id="where">Where it is</h2>
          <StopsMap
            stops={stops}
            description={`Map showing ${hotel.name}${airport ? ' and the airport of the city' : ''}`}
            height={340}
          />
        </section>
      ) : null}

      {landmarks.length > 0 ? (
        <section aria-labelledby="nearby">
          <h2 id="nearby">What is nearby</h2>
          <ul className="amenity-row">
            {landmarks.map((landmark) => (
              <li key={landmark.name}>
                {landmark.name} · {formatDistance(landmark.distanceKm)}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section aria-labelledby="includes" className="hotel-includes">
        <h2 id="includes">What this stay includes</h2>
        {hotel.amenities.length === 0 ? (
          <p className="field__hint">
            The provider did not report facilities we can map. Codes without a match are ignored
            rather than guessed.
          </p>
        ) : (
          <ul className="amenity-row amenity-row--features">
            {hotel.amenities.map((code) => (
              <li key={code}>{AMENITY_LABELS[code as keyof typeof AMENITY_LABELS] ?? code}</li>
            ))}
          </ul>
        )}
      </section>

      {stayPicker}

      <div className="hotel-detail">
        <div className="hotel-detail__main">
          <section aria-labelledby="rooms">
            <h2 id="rooms">
              Rooms for {formatDate(shownIn)} – {formatDate(shownOut)} · {nights} night
              {nights === 1 ? '' : 's'}
            </h2>

            {hotel.rooms.length === 0 ? (
              <EmptyState title="No room option is available for these dates" />
            ) : (
              <div
                className="room-options"
                role="radiogroup"
                aria-label={`Room options at ${hotel.name}`}
              >
                {hotel.rooms.map((room, index) => {
                  const deadline = formatDeadline(room.freeCancellationUntil)
                  const isChosen = room === chosen
                  return (
                    <label
                      key={`${room.offerId}-${index}`}
                      className={`room-option${isChosen ? ' room-option--chosen' : ''}`}
                    >
                      <div className="room-option__info">
                        <div className="room-option__head">
                          <strong className="room-option__name">{room.roomName}</strong>
                          <span className="room-option__board">
                            {BOARD_TYPE_LABELS[room.boardType]}
                          </span>
                        </div>
                        <ul className="room-option__meta">
                          {room.maxOccupancy ? <li>Sleeps {room.maxOccupancy}</li> : null}
                          <li
                            className={
                              room.refundable
                                ? 'room-option__policy--refundable'
                                : 'room-option__policy--nonrefundable'
                            }
                          >
                            {room.refundable
                              ? `Free cancellation${deadline ? ` until ${deadline}` : ''}`
                              : 'Non-refundable'}
                          </li>
                        </ul>
                      </div>

                      <div className="room-option__aside">
                        <div className="room-option__pricing">
                          <div className="room-option__total">
                            <PriceTag amount={room.totalAmount} currency={room.currency} />
                            <span className="room-option__nights">
                              for {nights} night{nights === 1 ? '' : 's'}
                            </span>
                          </div>
                          <div className="room-option__nightly">
                            <PriceTag amount={room.nightlyAmount} currency={room.currency} /> / night
                          </div>
                        </div>

                        <span className="room-option__pick">
                          <input
                            type="radio"
                            name="room"
                            value={index}
                            checked={isChosen}
                            onChange={() => setChosenIndex(index)}
                          />
                          <span>{isChosen ? 'Chosen' : 'Choose'}</span>
                        </span>
                      </div>
                    </label>
                  )
                })}
              </div>
            )}
          </section>

          <section aria-labelledby="reviews" style={{ marginTop: 'var(--space-6)' }}>
            <h2 id="reviews">Reviews</h2>
            <ReviewSection
              hotelId={hotel.hotelId}
              ourRating={hotel.ourRating}
              providerRating={hotel.providerRating}
            />
          </section>
        </div>

        <aside className="hotel-detail__rail">
          <div className="booking-rail">
            <h2 style={{ fontSize: 'var(--font-size-lg)' }}>Your stay</h2>
            <p className="booking-rail__chosen">
              {formatDate(checkIn)} → {formatDate(checkOut)} · {adults} adult
              {adults === 1 ? '' : 's'} · {rooms} room{rooms === 1 ? '' : 's'}
            </p>

            {chosen ? (
              <>
                {hotel.rooms.length > 1 ? (
                  <div className="booking-rail__picker">
                    <label htmlFor="rail-room-select" className="booking-rail__picker-label">
                      Room option
                    </label>
                    <Select
                      id="rail-room-select"
                      value={String(chosenIndex)}
                      onChange={(event) => setChosenIndex(Number(event.target.value))}
                      options={hotel.rooms.map((room, index) => ({
                        value: String(index),
                        label: `${room.roomName} — ${room.currency} ${room.totalAmount.toFixed(2)}`,
                      }))}
                    />
                  </div>
                ) : null}
                <p className="booking-rail__chosen" style={{ marginTop: 'var(--space-3)' }}>
                  <b>{chosen.roomName}</b>
                  <br />
                  {nights} × <PriceTag amount={chosen.nightlyAmount} currency={chosen.currency} />
                </p>
                <p className="booking-rail__total">
                  <span>Total</span>
                  <PriceTag amount={chosen.totalAmount} currency={chosen.currency} />
                </p>
                <p className="booking-rail__note">
                  {chosen.refundable
                    ? 'Free cancellation applies to this room; the exact deadline is shown above.'
                    : 'This room is non-refundable.'}{' '}
                  Provider offers are short-lived, so the price is confirmed again when the booking
                  starts.
                </p>
                <Button
                  variant="accent"
                  block
                  loading={booking}
                  onClick={() => (plan ? choose(chosen) : book(chosen))}
                >
                  {plan ? 'Choose this room' : 'Book this room'}
                </Button>
              </>
            ) : null}
          </div>

          <Recommendations catalog="hotels" />
        </aside>
      </div>
    </>
  )
}
