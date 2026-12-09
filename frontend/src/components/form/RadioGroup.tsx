import type { SelectOption } from './Select'

/** Single-choice filter (board type, sort direction, travel style). */
export function RadioGroup({
  legend,
  name,
  options,
  value,
  onChange,
  inline = false,
}: {
  legend: string
  name: string
  options: SelectOption[]
  value: string
  onChange: (next: string) => void
  inline?: boolean
}) {
  return (
    <fieldset className={`choice-group${inline ? ' choice-group--inline' : ''}`}>
      <legend className="field__label">{legend}</legend>
      {options.map((option) => (
        <label className="choice" key={option.value}>
          <input
            type="radio"
            name={name}
            value={option.value}
            checked={value === option.value}
            onChange={() => onChange(option.value)}
          />
          <span>{option.label}</span>
        </label>
      ))}
    </fieldset>
  )
}
