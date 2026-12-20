import { Link } from 'react-router-dom'
import { getHotelOffers } from '../../api/hotels'
import type { Booking } from '../../api/bookings'
import { StopsMap, type Stop } from '../../components/map/StopsMap'
import { useAsync } from '../../hooks/useAsync'
import { type BookedPlace, flightPlaces, googleMapsUrl, hotelPlace } from './booking-places'

/** The places of a booking on one map: the airports and the hotel, with the distance between them to open. */
export function PlacesMap({ places, title = 'Where it is' }: { places: BookedPlace[]; title?: string }) {
  if (places.length === 0) return null
  const stops: Stop[] = places.map((place, index) => ({
    id: place.id,
    name: place.name,
    lat: place.lat,
    lon: place.lon,
    number: index + 1,
    tone: place.tone,
  }))
  return (
    <section className="booked-places" aria-labelledby="booked-places-title">
      <h2 id="booked-places-title" className="booking-rail__title">
        {title}
      </h2>
      <StopsMap stops={stops} compact description={`Map of ${places.map((place) => place.name).join(', ')}`} height={320} />
      <ol className="booked-places__list">
        {places.map((place, index) => (
          <li key={place.id}>
            <b className={`booked-places__no booked-places__no--${place.tone}`}>{index + 1}</b>
            <span>
              <strong>{place.name}</strong>
              {place.note ? <small>{place.note}</small> : null}
            </span>
            <a href={googleMapsUrl(place)} target="_blank" rel="noreferrer" className="btn btn--secondary btn--sm">
              Open in Google Maps
            </a>
          </li>
        ))}
      </ol>
    </section>
  )
}

/** The map of one booking: a flight shows its airports, a hotel shows where it is. */
export function BookedPlaces({ booking }: { booking: Booking }) {
  const details = booking.snapshotDetails
  const needsLookup =
    booking.itemType === 'HOTEL' &&
    typeof details?.latitude !== 'number' &&
    Boolean(details?.source && details?.externalId)
  // bookings made before the position was kept with them: ask the hotel again, and fall back to the city
  const found = useAsync(
    () =>
      getHotelOffers(details?.source ?? '', details?.externalId ?? '', {
        checkIn: booking.serviceStartDate,
        checkOut: booking.serviceEndDate,
        adults: Math.max(1, booking.travelerCount),
      }).catch(() => null),
    [booking.id],
    { enabled: needsLookup },
  )

  if (booking.itemType === 'FLIGHT') return <PlacesMap places={flightPlaces(booking)} title="Airports" />
  if (booking.itemType === 'HOTEL') {
    if (needsLookup && found.loading) return <p className="field__hint">Finding the hotel on the map…</p>
    const { place, exact, address } = hotelPlace(booking, found.data)
    if (!place) return address ? <p>{address}</p> : null
    return (
      <>
        <PlacesMap places={[place]} title="Where the hotel is" />
        {booking.snapshotDetails?.source && booking.snapshotDetails.externalId ? (
          <p>
            <Link
              className="btn btn--secondary"
              to={`/hotels/${encodeURIComponent(booking.snapshotDetails.source)}/${encodeURIComponent(booking.snapshotDetails.externalId)}?checkIn=${booking.serviceStartDate}&checkOut=${booking.serviceEndDate}&adults=${Math.max(1, booking.travelerCount)}`}
            >
              Open the hotel page
            </Link>
          </p>
        ) : null}
        {!exact ? <p className="field__hint">The exact place of this hotel is not known, so the map shows the city centre.</p> : null}
      </>
    )
  }
  return null
}
