import type { TextareaHTMLAttributes } from 'react'

export interface TextareaProps extends TextareaHTMLAttributes<HTMLTextAreaElement> {
  invalid?: boolean
}

/** Multi-line text, used by the review form (WBS-12.2) and trip notes. */
export function Textarea({ invalid = false, id, className, ...rest }: TextareaProps) {
  return (
    <textarea
      id={id}
      className={['textarea', className ?? ''].filter(Boolean).join(' ')}
      aria-invalid={invalid || undefined}
      aria-describedby={invalid && id ? `${id}-error` : undefined}
      {...rest}
    />
  )
}
