/**
 * Shows a price in the currency the provider returned. The platform never
 * converts currencies (travel-api-research v1.0 section 7), so `currency` is
 * required.
 */
export function PriceTag({
  amount,
  currency,
  unit,
}: {
  amount: number
  currency: string
  unit?: string
}) {
  const formatted = new Intl.NumberFormat('en-GB', {
    style: 'currency',
    currency,
    currencyDisplay: 'code',
    maximumFractionDigits: 2,
  }).format(amount)

  return (
    <span className="price">
      {formatted}
      {unit ? <span className="price__unit">{unit}</span> : null}
    </span>
  )
}
