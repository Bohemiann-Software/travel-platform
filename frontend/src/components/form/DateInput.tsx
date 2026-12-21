import { useEffect, useRef } from 'react'
import { format, isValid, parseISO } from 'date-fns'
import { enGB } from 'date-fns/locale'
import DatePicker from 'react-datepicker'

export interface DateInputProps {
  id?: string
  className?: string
  value: string
  onChange: (value: string) => void
  min?: string
  max?: string
  placeholder?: string
  required?: boolean
  disabled?: boolean
  invalid?: boolean
  'aria-label'?: string
}

function parseDate(value: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const date = parseISO(value)
  return isValid(date) && format(date, 'yyyy-MM-dd') === value ? date : null
}

function validateInput(input: HTMLInputElement, min?: string, max?: string) {
  const value = input.value
  const valid = !value || (parseDate(value) !== null && (!min || value >= min) && (!max || value <= max))
  input.setCustomValidity(valid ? '' : 'Enter a valid date within the allowed range (YYYY-MM-DD).')
}

export function DateInput({
  id, className, value, onChange, min, max, placeholder = 'YYYY-MM-DD', required, disabled, invalid = false, 'aria-label': ariaLabel,
}: DateInputProps) {
  const picker = useRef<DatePicker>(null)

  useEffect(() => {
    const input = picker.current?.input
    if (input instanceof HTMLInputElement) validateInput(input, min, max)
  }, [value, min, max])

  return (
    <DatePicker
      ref={picker}
      id={id}
      className={['input', className ?? ''].filter(Boolean).join(' ')}
      selected={parseDate(value)}
      onChange={(date: Date | null) => {
        const input = picker.current?.input
        if (input instanceof HTMLInputElement) input.setCustomValidity('')
        onChange(date ? format(date, 'yyyy-MM-dd') : '')
      }}
      onBlur={(event) => {
        const input = event.target
        if (input instanceof HTMLInputElement) {
          window.setTimeout(() => validateInput(input, min, max), 0)
        }
      }}
      customInput={<input onInput={(event) => validateInput(event.currentTarget, min, max)} />}
      minDate={min ? parseDate(min) ?? undefined : undefined}
      maxDate={max ? parseDate(max) ?? undefined : undefined}
      locale={enGB}
      dateFormat="yyyy-MM-dd"
      dateFormatCalendar="MMMM yyyy"
      placeholderText={placeholder}
      strictParsing
      required={required}
      disabled={disabled}
      aria-label={ariaLabel}
      aria-invalid={invalid ? 'true' : undefined}
      aria-describedby={invalid && id ? `${id}-error` : undefined}
    />
  )
}
