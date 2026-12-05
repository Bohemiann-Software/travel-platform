import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/auth-context'
import { AuthShell, Button, ErrorMessage, FormField, Input } from '../components'

/**
 * Log in (design flow screen 01, UC-02). Field errors come from the backend
 * validation map, the 401 message comes from the backend envelope.
 */
export function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const next = searchParams.get('next') || '/'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setSubmitting(true)
    setFormError(null)
    setFieldErrors({})
    try {
      await login({ email, password })
      navigate(next, { replace: true })
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fieldErrors)
        setFormError(Object.keys(cause.fieldErrors).length > 0 ? null : cause.message)
      } else {
        setFormError('Login failed. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell
      title="Sign in to plan and book"
      subtitle="Your trips, bookings and saved searches stay with your account."
      formTitle="I have an account"
      other={{
        title: 'Create an account',
        body: 'It takes a minute. You need one to book, to plan a trip and to leave a review.',
        to: '/register',
        label: 'Create an account',
        accent: true,
      }}
    >
      <form onSubmit={onSubmit} noValidate>
        {formError ? <ErrorMessage message={formError} /> : null}
        <FormField id="login-email" label="Email" required error={fieldErrors.email}>
          <Input
            id="login-email"
            type="email"
            autoComplete="email"
            value={email}
            invalid={Boolean(fieldErrors.email)}
            onChange={(event) => setEmail(event.target.value)}
            required
          />
        </FormField>
        <FormField id="login-password" label="Password" required error={fieldErrors.password}>
          <Input
            id="login-password"
            type="password"
            autoComplete="current-password"
            value={password}
            invalid={Boolean(fieldErrors.password)}
            onChange={(event) => setPassword(event.target.value)}
            required
          />
        </FormField>
        <Button type="submit" loading={submitting} block>
          Sign in
        </Button>
      </form>
      <p className="auth__aside">
        <Link to="/forgot-password">Forgot your password?</Link>
      </p>
    </AuthShell>
  )
}
