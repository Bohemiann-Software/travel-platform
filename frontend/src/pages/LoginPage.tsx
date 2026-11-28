import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/auth-context'
import { Button, ErrorMessage, FormField, Input, PageHeader } from '../components'

/**
 * Log in (Figure 3, UC-02). Field errors come from the backend validation map,
 * the 401 message comes from the backend envelope.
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
    <div className="container--narrow">
      <PageHeader title="Log in" subtitle="Use your account to book, plan trips and write reviews." />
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
          Log in
        </Button>
      </form>
      <p style={{ marginTop: 'var(--space-4)' }}>
        <Link to="/forgot-password">Forgot your password?</Link> ·{' '}
        <Link to="/register">Create an account</Link>
      </p>
    </div>
  )
}
