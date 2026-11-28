/**
 * 1-5 whole-number rating used by the review form (FR-55). Keyboard users can
 * tab to each star; the current value is announced through aria-pressed.
 */
export function RatingInput({
  legend,
  value,
  onChange,
  max = 5,
}: {
  legend: string
  value: number
  onChange: (next: number) => void
  max?: number
}) {
  return (
    <fieldset className="rating-input" aria-label={legend}>
      {Array.from({ length: max }).map((_item, index) => {
        const rating = index + 1
        const on = rating <= value
        return (
          <button
            key={rating}
            type="button"
            className={`rating-input__star${on ? ' rating-input__star--on' : ''}`}
            aria-pressed={on}
            aria-label={`${rating} out of ${max}`}
            onClick={() => onChange(rating)}
          >
            <span aria-hidden="true">{on ? '★' : '☆'}</span>
          </button>
        )
      })}
    </fieldset>
  )
}
