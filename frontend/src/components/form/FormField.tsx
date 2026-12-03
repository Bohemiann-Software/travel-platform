import type { ReactNode } from 'react'

/**
 * Label + control + hint + error for one field. Every input on the platform is
 * wrapped in this component, so labels and error texts are never forgotten.
 * The error string comes from ApiError.fieldErrors, which the backend fills
 * from Jakarta Bean Validation.
 */
export function FormField({
  id,
  label,
  error,
  hint,
  required = false,
  children,
}: {
  id: string
  label: string
  error?: string
  hint?: string
  required?: boolean
  children: ReactNode
}) {
  return (
    <div className="field">
      <label className="field__label" htmlFor={id}>
        {label}
        {required ? (
          <abbr className="field__required" title="required">
            *
          </abbr>
        ) : null}
      </label>
      {children}
      {hint ? (
        <span className="field__hint" id={`${id}-hint`}>
          {hint}
        </span>
      ) : null}
      {error ? (
        <span className="field__error" id={`${id}-error`} role="alert">
          {error}
        </span>
      ) : null}
    </div>
  )
}
