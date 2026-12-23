import type { PackageResponse } from '../../api/packages'
import { PriceTag } from '../../components'

/** The price of a package: with a discount the old price is struck through beside the price to pay. */
export function PackagePrice({ packageItem }: { packageItem: PackageResponse }) {
  const original = packageItem.originalPricePerPerson
  const discounted = typeof original === 'number' && original > packageItem.pricePerPerson
  return (
    <span className="pkg-price">
      {discounted ? (
        <s className="pkg-price__was" aria-label={`Was ${original} ${packageItem.currency}`}>
          {packageItem.currency} {original.toFixed(2)}
        </s>
      ) : null}
      {packageItem.startingOptions?.length ? <span>From </span> : null}
      <PriceTag amount={packageItem.pricePerPerson} currency={packageItem.currency} unit="for 1 adult" />
    </span>
  )
}
