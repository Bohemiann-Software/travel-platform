import { Button } from './Button'

/** Guests, rooms and traveller counts; keeps the value inside [min, max]. */
export function NumberStepper({
  label,
  value,
  onChange,
  min = 1,
  max = 9,
}: {
  label: string
  value: number
  onChange: (next: number) => void
  min?: number
  max?: number
}) {
  return (
    <div className="stepper">
      <span className="field__label">{label}</span>
      <div className="stepper__controls">
        <Button
          variant="secondary"
          size="sm"
          aria-label={`Decrease ${label}`}
          disabled={value <= min}
          onClick={() => onChange(Math.max(min, value - 1))}
        >
          -
        </Button>
        <output className="stepper__value">{value}</output>
        <Button
          variant="secondary"
          size="sm"
          aria-label={`Increase ${label}`}
          disabled={value >= max}
          onClick={() => onChange(Math.min(max, value + 1))}
        >
          +
        </Button>
      </div>
    </div>
  )
}
