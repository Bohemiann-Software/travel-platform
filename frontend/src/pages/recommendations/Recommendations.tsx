import { useId, useState } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom'
import {
  getRecommendations,
  type Catalog,
  type HotelRecommendation,
  type PackageRecommendation,
} from '../../api/recommendations'
import { useAuth } from '../../auth/auth-context'
import { ErrorMessage, PriceTag, Skeleton } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { parseSearchParams } from '../hotels/hotel-search-params'
import './recommendations.css'

/** Marks an item that fills up a personal list without matching the traveller. */
function PopularNote({ show }: { show: boolean }) {
  return show ? <span className="rec-card__popular">Popular choice</span> : null
}

function HotelCard({ hotel, stay, popular }: { hotel: HotelRecommendation; stay: string; popular: boolean }) {
  const [failed, setFailed] = useState(false)
  const photo = hotel.thumbnailUrl || hotel.mainPhotoUrl
  const href = `/hotels/${encodeURIComponent(hotel.source)}/${encodeURIComponent(hotel.externalId)}?${stay}`
  return (
    // the city goes along in the link state: when the stay has no rooms on these dates, the page can offer its city
    <Link className="rec-card" to={href} state={{ city: hotel.city, country: hotel.country }}>
      <span className="rec-card__tile" aria-hidden="true">
        {photo && !failed ? (
          <img src={photo} alt="" loading="lazy" onError={() => setFailed(true)} />
        ) : (
          hotel.name.trim().split(/\s+/, 2).map(word => word[0]).join('').toUpperCase()
        )}
      </span>
      <span className="rec-card__details">
        <strong>{hotel.name}</strong>
        <span>{[hotel.city, hotel.country].filter(Boolean).join(', ')}</span>
        {hotel.stars ? <span>{hotel.stars} {hotel.stars === 1 ? 'star' : 'stars'}</span> : null}
        <PopularNote show={popular} />
      </span>
      <span className="rec-card__arrow" aria-hidden="true">›</span>
    </Link>
  )
}

function PackageCard({ trip, popular }: { trip: PackageRecommendation; popular: boolean }) {
  return (
    <Link className="rec-card" to={`/packages/${trip.id}`}>
      <span className="rec-card__tile rec-card__days">
        <strong>{trip.durationDays}</strong>
        {' '}{trip.durationDays === 1 ? 'day' : 'days'}
      </span>
      <span className="rec-card__details">
        <strong>{trip.title}</strong>
        <span>{trip.destination}</span>
        <PriceTag amount={trip.pricePerPerson} currency={trip.currency} unit="per person" />
        <PopularNote show={popular} />
      </span>
      <span className="rec-card__arrow" aria-hidden="true">›</span>
    </Link>
  )
}

function RankedList({ catalog, limit }: { catalog: Catalog; limit: number }) {
  const titleId = useId()
  const { source, externalId, packageId } = useParams()
  const [params] = useSearchParams()
  // Fetch one spare on detail pages so excluding the open item still leaves up to five.
  const onDetail = catalog === 'hotels' ? Boolean(externalId) : Boolean(packageId)
  const count = onDetail ? limit + 1 : limit
  const { data, loading, error, reload } = useAsync(
    () => getRecommendations(catalog, count),
    [catalog, count],
  )
  const items = (data ?? []).filter(item => 'source' in item
    ? item.source !== source || item.externalId !== externalId
    : item.id !== Number(packageId),
  ).slice(0, limit)
  const noun = catalog === 'hotels' ? 'Hotels' : 'Packages'
  // the matches come first, so the first item tells whether there are any
  const personal = items.length > 0 && items[0].personalised
  const title = items.length === 0 ? noun : personal ? `${noun} for you` : `Popular ${catalog}`
  const stay = parseSearchParams(params)
  const query = new URLSearchParams({
    checkIn: stay.checkIn, checkOut: stay.checkOut, adults: String(stay.adults),
    rooms: String(stay.rooms), currency: stay.currency ?? 'EUR',
  }).toString()

  return (
    <section aria-labelledby={titleId} aria-busy={loading}>
      <h2 id={titleId}>{title}</h2>
      {loading ? (
        <Skeleton lines={3} height={18} />
      ) : error ? (
        <ErrorMessage message={error} onRetry={reload} />
      ) : items.length === 0 ? (
        <p className="rec-panel__note">No {catalog} to recommend right now.</p>
      ) : (
        <ol className="rec-panel__list">
          {items.map(item => (
            <li key={item.id}>
              {'source' in item
                ? <HotelCard hotel={item} stay={query} popular={personal && !item.personalised} />
                : <PackageCard trip={item} popular={personal && !item.personalised} />}
            </li>
          ))}
        </ol>
      )}
    </section>
  )
}

/** The home rail previews both catalogs. Each list loads and retries independently. */
export function Recommendations({ catalog }: { catalog?: Catalog }) {
  const { user, status } = useAuth()
  const { pathname, search } = useLocation()
  if (status === 'loading') return null
  if (!user?.id) {
    return (
      <section className="rec-panel">
        <h2>{catalog === 'hotels' ? 'Similar stays you may like' : 'Picked for you'}</h2>
        <p className="rec-panel__note">Get suggestions based on your travel preferences and past bookings.</p>
        <Link to={`/login?next=${encodeURIComponent(pathname + search)}`}>Log in for recommendations</Link>
      </section>
    )
  }

  return (
    <div className="rec-panel" key={user.id}>
      {catalog ? (
        <RankedList catalog={catalog} limit={5} />
      ) : (
        <>
          <RankedList catalog="hotels" limit={2} />
          <RankedList catalog="packages" limit={2} />
        </>
      )}
      <Link to="/profile?tab=preferences">Travel preferences</Link>
    </div>
  )
}
