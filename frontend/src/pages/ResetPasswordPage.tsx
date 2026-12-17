import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { resetPassword } from '../api/auth'
import { ApiError } from '../api/client'
import { AuthShell, Button, ErrorMessage, FormField, Input, useToast } from '../components'

/**
 * Password reset confirmation (UC-03, FR-04).
 * Reads the single-use token from `?token=...` and submits it with the new password.
 */
export function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')?.trim() ?? ''
  const navigate = useNavigate()
  const { showToast } = useToast()

  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError(null)
    setFieldErrors({})

    if (newPassword !== confirmPassword) {
      setFieldErrors({ confirmPassword: 'Passwords do not match.' })
      return
    }

    setSubmitting(true)
    try {
      await resetPassword({ token, newPassword })
      showToast('Your password has been reset. You can now sign in.', 'success')
      navigate('/login', { replace: true })
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fieldErrors)
        setFormError(Object.keys(cause.fieldErrors).length > 0 ? null : cause.message)
      } else {
        setFormError('Could not reset password. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell
      title="Set a new password"
      subtitle="Choose a new password for your Travel Platform account."
      switchLink={{
        prompt: 'Back to',
        to: '/login',
        label: 'Sign in',
      }}
    >
      {!token ? (
        <div>
          <ErrorMessage message="This password reset link is missing a token. Please request a new one." />
          <p className="auth__aside">
            <Link to="/forgot-password">Request a new reset link</Link>
          </p>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate>
          {formError ? (
            <>
              <ErrorMessage message={formError} />
              <p className="auth__aside">
                <Link to="/forgot-password">Request a new reset link</Link>
              </p>
            </>
          ) : null}
          <FormField
            id="reset-password"
            label="New password"
            required
            hint="At least 8 characters."
            error={fieldErrors.newPassword}
          >
            <Input
              id="reset-password"
              type="password"
              autoComplete="new-password"
              minLength={8}
              value={newPassword}
              invalid={Boolean(fieldErrors.newPassword)}
              onChange={(event) => setNewPassword(event.target.value)}
              required
            />
          </FormField>
          <FormField
            id="reset-confirm-password"
            label="Confirm new password"
            required
            error={fieldErrors.confirmPassword}
          >
            <Input
              id="reset-confirm-password"
              type="password"
              autoComplete="new-password"
              minLength={8}
              value={confirmPassword}
              invalid={Boolean(fieldErrors.confirmPassword)}
              onChange={(event) => setConfirmPassword(event.target.value)}
              required
            />
          </FormField>
          <Button type="submit" variant="accent" loading={submitting} block>
            Reset password
          </Button>
        </form>
      )}
    </AuthShell>
  )
}
