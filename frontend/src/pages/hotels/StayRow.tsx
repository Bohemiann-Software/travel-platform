import { Link } from 'react-router-dom'
import { BOARD_TYPE_LABELS, type HotelSummary } from '../../api/hotels'

/** First letters of the name, as the design flow shows them on the tile. */
function initials(name: string): string {
  const letters = name.replace(/[^A-Za-zÀ-ɏ ]/g, '').trim()
  if (!letters) return '•••'
  const words = letters.split(/\s+/)
  if (words.length >= 3) return words.slice(0, 3).map((word) => word[0]).join('').toUpperCase()
  return letters.replace(/\s/g, '').slice(0, 3).toUpperCase()
}

function money(amount: number, currency: string): string {
  return new Intl.NumberFormat('en-GB', {
    style: 'currency',
    currency,
    currencyDisplay: 'narrowSymbol',
    maximumFractionDigits: 0,
  }).format(amount)
}

/**
 * One stay in the result list, laid out as in the design flow: a tile with the
 * initials (or the photo when the provider gave one), the name with where it
 * is, the rating, the board type, the nightly price and the compare box.
 *
 * The rating shown here is the provider's own score, and it says so; our
 * average is a different number and appears once reviews exist (WBS-12.1).
 */
export function StayRow({
  hotel,
  detailHref,
  compared,
  compareDisabled,
  onCompareChange,
  selected = false,
  onShowOnMap,
  tripState = 'idle',
  onAddToTrip,
  addLabel = 'Choose',
}: {
  hotel: HotelSummary
  detailHref: string
  compared: boolean
  compareDisabled: boolean
  onCompareChange: (next: boolean) => void
  /** This stay is the one highlighted on the map. */
  selected?: boolean
  /** Present only when the stay has a position to show. */
  onShowOnMap?: () => void
  /** Whether this stay is in My trips already, or is being put there. */
  tripState?: 'idle' | 'saving' | 'added'
  onAddToTrip?: () => void
  addLabel?: string
}) {
  const { offer } = hotel
  const ourAverage = hotel.ourRating?.average ?? null
  const photo = hotel.thumbnailUrl ?? hotel.mainPhotoUrl

  return (
    <article
      id={`stay-${hotel.source}-${hotel.externalId}`}
      className={`stay-row${compared ? ' stay-row--selected' : ''}${selected ? ' stay-row--on-map' : ''}`}
    >
      <div className="stay-row__tile" aria-hidden="true">
        {photo ? <img src={photo} alt="" loading="lazy" /> : initials(hotel.name)}
      </div>

      <div>
        <h3 className="stay-row__name">
          <Link to={detailHref}>{hotel.name}</Link>
        </h3>
        <p className="stay-row__where">
          {[hotel.address, hotel.city].filter(Boolean).join(' · ') || hotel.city}
          {hotel.stars ? ` · ${hotel.stars} stars` : ''}
        </p>
      </div>

      <div className="stay-row__where">
        {ourAverage !== null ? (
          <>
            {ourAverage.toFixed(1)} <span>({hotel.ourRating.count}) ours</span>
          </>
        ) : hotel.providerRating ? (
          <>
            {hotel.providerRating.toFixed(1)}{' '}
            <span>
              {hotel.providerReviewCount ? `(${hotel.providerReviewCount}) ` : ''}external
            </span>
          </>
        ) : (
          <span>not rated</span>
        )}
      </div>

      <p className="stay-row__board">
        {BOARD_TYPE_LABELS[offer.boardType]}
        {offer.refundable ? ' · free cancellation' : ''}
      </p>

      <p className="stay-row__price">
        {money(offer.nightlyAmount, offer.currency)}
        <span className="stay-row__per">per night</span>
      </p>

      <div>
        {onAddToTrip ? (
          <button
            type="button"
            className="btn btn--accent btn--sm stay-row__add"
            disabled={tripState !== 'idle'}
            onClick={onAddToTrip}
          >
            {tripState === 'added' ? 'In My trips' : tripState === 'saving' ? 'Adding…' : addLabel}
          </button>
        ) : null}
        <Link to={detailHref} className="btn btn--secondary btn--sm">
          View
        </Link>
        {onShowOnMap ? (
          <button type="button" className="stay-row__map" aria-pressed={selected} onClick={onShowOnMap}>
            <svg width="14" height="18" viewBox="0 0 14 18" aria-hidden="true" focusable="false">
              <path
                d="M7 17s6-5.2 6-10A6 6 0 0 0 1 7c0 4.800 6 10 6 10Z"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.800"
                strokeLinejoin="round"
              />
              <circle cx="7" cy="7" r="2.200" fill="none" stroke="currentColor" strokeWidth="1.800" />
            </svg>
            Show on map
          </button>
        ) : null}
        <label className="choice stay-row__compare" style={{ marginTop: 'var(--space-2)' }}>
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
