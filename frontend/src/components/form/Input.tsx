import type { InputHTMLAttributes } from 'react'

export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  invalid?: boolean
}

/** Text-like input. Pair it with FormField so it always has a label. */
export function Input({ invalid = false, id, className, ...rest }: InputProps) {
  return (
    <input
      id={id}
      className={['input', className ?? ''].filter(Boolean).join(' ')}
      aria-invalid={invalid || undefined}
      aria-describedby={invalid && id ? `${id}-error` : undefined}
      {...rest}
    />
  )
}
