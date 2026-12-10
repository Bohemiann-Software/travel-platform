/**
 * The chip row the design flow uses to narrow a list: "All · 6", "Upcoming · 4",
 * "Past · 1", "Cancelled · 1" on My bookings, and the same shape above the
 * admin lists.
 *
 * It is a group of buttons rather than tabs, because it filters a list that is
 * already on the page; `aria-pressed` tells a screen reader which filter is on.
 */
export interface SegmentedOption {
  value: string
  label: string
  /** Shown after the label, as the flow shows the number of matching rows. */
  count?: number
}

export function SegmentedTabs({
  options,
  value,
  onChange,
  label,
}: {
  options: SegmentedOption[]
  value: string
  onChange: (value: string) => void
  label: string
}) {
  return (
    <div className="segmented" role="group" aria-label={label}>
      {options.map((option) => (
        <button
          key={option.value}
          type="button"
          className="segmented__item"
          aria-pressed={option.value === value}
          onClick={() => onChange(option.value)}
        >
          {option.label}
          {option.count === undefined ? null : (
            <span className="segmented__count"> · {option.count}</span>
          )}
        </button>
      ))}
    </div>
  )
}
