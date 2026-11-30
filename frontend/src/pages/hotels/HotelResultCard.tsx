import { Link } from 'react-router-dom'
import { Badge, PriceTag, RatingSummary, Stars } from '../../components'
import { AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, type HotelSummary } from '../../api/hotels'

const VISIBLE_AMENITIES = 4

function priceLevelLabel(level?: number | null): string | null {
  if (!level || level < 1) return null
  return '$'.repeat(Math.min(level, 5))
}

/**
 * One row of the hotel result list (Figure 5 of the UI design).
 *
 * The two ratings are rendered by the same component but with different
 * sources, so the page can never present the provider score as ours.
 */
export function HotelResultCard({
  hotel,
  detailHref,
  compared,
  compareDisabled,
  onCompareChange,
}: {
  hotel: HotelSummary
  detailHref: string
  compared: boolean
  compareDisabled: boolean
  onCompareChange: (next: boolean) => void
}) {
  const { offer } = hotel
  const level = priceLevelLabel(hotel.priceLevel)
  const amenities = hotel.amenities ?? []

  return (
    <article className="hotel-row">
      <div className="hotel-row__media">
        {hotel.mainPhotoUrl || hotel.thumbnailUrl ? (
          <img
            src={hotel.mainPhotoUrl ?? hotel.thumbnailUrl ?? ''}
            alt={`${hotel.name} photo`}
            loading="lazy"
          />
        ) : (
          <span className="hotel-row__no-photo">No photo</span>
        )}
      </div>

      <div className="hotel-row__body">
        <h3 className="hotel-row__name">
          <Link to={detailHref}>{hotel.name}</Link>{' '}
          {hotel.stars ? <Stars value={hotel.stars} label={`${hotel.stars} star hotel`} /> : null}
          {/* UI-03 labels the provider score on the card; ours stays a separate line */}
          {hotel.providerRating ? (
            <Badge tone="info">
              External rating {hotel.providerRating.toFixed(1)}
              {hotel.providerReviewCount ? ` (${hotel.providerReviewCount})` : ''}
            </Badge>
          ) : null}
        </h3>

        <p className="hotel-row__meta">
          {[hotel.city, hotel.countryCode].filter(Boolean).join(', ')}
          {hotel.address ? ` · ${hotel.address}` : ''}
        </p>

        <p className="hotel-row__ratings">
          <RatingSummary
            average={hotel.ourRating?.average ?? null}
            count={hotel.ourRating?.count}
            source="ours"
          />
        </p>

        {amenities.length > 0 ? (
          <p className="hotel-row__amenities">
            {amenities.slice(0, VISIBLE_AMENITIES).map((code) => (
              <Badge key={code} tone="muted">
                {AMENITY_LABELS[code as keyof typeof AMENITY_LABELS] ?? code}
              </Badge>
            ))}
            {amenities.length > VISIBLE_AMENITIES ? (
              <span className="hotel-row__more">+{amenities.length - VISIBLE_AMENITIES} more</span>
            ) : null}
          </p>
        ) : null}

        <p className="hotel-row__room">
          {offer.roomName} · {BOARD_TYPE_LABELS[offer.boardType]}
          {offer.refundable ? ' · free cancellation' : ' · non-refundable'}
        </p>
      </div>

      <div className="hotel-row__price">
        <PriceTag amount={offer.nightlyAmount} currency={offer.currency} unit="per night" />
        <span className="hotel-row__total">
          <PriceTag amount={offer.totalAmount} currency={offer.currency} unit="total" />
        </span>
        {level ? (
          <span className="hotel-row__level" title={`Price level ${hotel.priceLevel} of 5`}>
            {level}
          </span>
        ) : null}
        {/* a link, styled as the shared button: the target is a page, not an action */}
        <Link to={detailHref} className="btn btn--primary btn--sm">
          View
        </Link>
        <label className="choice hotel-row__compare">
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
