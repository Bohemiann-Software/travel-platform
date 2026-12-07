import { Select, type SelectOption } from '../form/Select'

/** Sorting control used by every result list. */
export function SortSelect({
  id = 'sort',
  value,
  options,
  onChange,
  label = 'Sort by',
}: {
  id?: string
  value: string
  options: SelectOption[]
  onChange: (value: string) => void
  label?: string
}) {
  return (
    <label className="choice" htmlFor={id}>
      <span>{label}</span>
      <Select
        id={id}
        value={value}
        options={options}
        onChange={(event) => onChange(event.target.value)}
      />
    </label>
  )
}
