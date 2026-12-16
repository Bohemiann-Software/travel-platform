import { useState } from 'react'
import { Link } from 'react-router-dom'
import { forgotPassword } from '../api/auth'
import { ApiError } from '../api/client'
import { AuthShell, Button, ErrorMessage, FormField, Input } from '../components'

/**
 * Password reset request (design flow screen 01, UC-03).
 * Always shows the same confirmation message whether or not the email exists.
 */
export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setSubmitting(true)
    setFormError(null)
    setFieldErrors({})
    try {
      await forgotPassword({ email })
      setSubmitted(true)
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fieldErrors)
        setFormError(Object.keys(cause.fieldErrors).length > 0 ? null : cause.message)
      } else {
        setFormError('Could not send password reset request. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell
      title="Reset password"
      subtitle="Enter your email address and we will send you a reset link."
      switchLink={{
        prompt: 'Remembered your password?',
        to: '/login',
        label: 'Sign in',
      }}
    >
      {submitted ? (
        <div role="status">
          <p>
            If an account exists for <strong>{email.trim()}</strong>, we sent a password reset link.
            Check your inbox and follow the link to choose a new password.
          </p>
          <p className="auth__aside">
            <Link to="/login">Return to sign in</Link>
          </p>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate>
          {formError ? <ErrorMessage message={formError} /> : null}
          <FormField id="forgot-email" label="Email" required error={fieldErrors.email}>
            <Input
              id="forgot-email"
              type="email"
              autoComplete="email"
              value={email}
              invalid={Boolean(fieldErrors.email)}
              onChange={(event) => setEmail(event.target.value)}
              required
            />
          </FormField>
          <Button type="submit" loading={submitting} block>
            Send reset link
          </Button>
        </form>
      )}
    </AuthShell>
  )
}
