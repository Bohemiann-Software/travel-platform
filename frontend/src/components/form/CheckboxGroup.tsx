import type { SelectOption } from './Select'

/**
 * Multi-select filter used for amenities and star ratings on the hotel search
 * page (FR-13) and for airlines on the flight search page (FR-08).
 */
export function CheckboxGroup({
  legend,
  options,
  value,
  onChange,
  inline = false,
}: {
  legend: string
  options: SelectOption[]
  value: string[]
  onChange: (next: string[]) => void
  inline?: boolean
}) {
  const toggle = (option: string) => {
    onChange(value.includes(option) ? value.filter((item) => item !== option) : [...value, option])
  }

  return (
    <fieldset className={`choice-group${inline ? ' choice-group--inline' : ''}`}>
      <legend className="field__label">{legend}</legend>
      {options.map((option) => (
        <label className="choice" key={option.value}>
          <input
            type="checkbox"
            checked={value.includes(option.value)}
            onChange={() => toggle(option.value)}
          />
          <span>{option.label}</span>
        </label>
      ))}
    </fieldset>
  )
}
