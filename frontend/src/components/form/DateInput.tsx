import type { InputHTMLAttributes } from 'react'

export interface DateInputProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'type'> {
  invalid?: boolean
}

/**
 * Native date input, so the platform needs no date-picker dependency.
 * Values are ISO dates (yyyy-MM-dd), which is what the backend expects for
 * check-in / check-out and trip dates.
 */
export function DateInput({ invalid = false, id, className, ...rest }: DateInputProps) {
  return (
    <input
      type="date"
      id={id}
      className={['input', className ?? ''].filter(Boolean).join(' ')}
      aria-invalid={invalid || undefined}
      aria-describedby={invalid && id ? `${id}-error` : undefined}
      {...rest}
    />
  )
}
