/**
 * Average rating with its source. Our own average (from the reviews table) and
 * the external provider rating must always be labelled separately
 * (travel-api-research v1.0 section 4).
 */
export function RatingSummary({
  average,
  count,
  source = 'ours',
}: {
  average: number | null
  count?: number
  source?: 'ours' | 'provider'
}) {
  if (average === null || average === undefined) {
    return <span className="rating-summary__source">No ratings yet</span>
  }

  return (
    <span className="rating-summary">
      <span className="rating-summary__value">{average.toFixed(1)} / 5</span>
      <span className="rating-summary__source">
        {source === 'ours'
          ? `our reviews${count === undefined ? '' : ` (${count})`}`
          : 'provider rating'}
      </span>
    </span>
  )
}
