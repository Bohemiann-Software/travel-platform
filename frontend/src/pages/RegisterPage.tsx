import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/auth-context'
import { Button, ErrorMessage, FormField, Input, PageHeader, useToast } from '../components'

/** Register (Figure 3, UC-01). Password rule comes from RegisterRequest. */
export function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const { showToast } = useToast()

  const [form, setForm] = useState({
    firstName: '',
    lastName: '',
    email: '',
    password: '',
    phoneNumber: '',
  })
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const update = (key: keyof typeof form) => (event: React.ChangeEvent<HTMLInputElement>) =>
    setForm((current) => ({ ...current, [key]: event.target.value }))

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setSubmitting(true)
    setFormError(null)
    setFieldErrors({})
    try {
      await register({ ...form, phoneNumber: form.phoneNumber || undefined })
      showToast('Welcome! Your account is ready.', 'success')
      navigate('/', { replace: true })
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fieldErrors)
        setFormError(Object.keys(cause.fieldErrors).length > 0 ? null : cause.message)
      } else {
        setFormError('Registration failed. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="container--narrow">
      <PageHeader title="Create an account" subtitle="You need an account to book and to review." />
      <form onSubmit={onSubmit} noValidate>
        {formError ? <ErrorMessage message={formError} /> : null}
        <FormField id="reg-first" label="First name" required error={fieldErrors.firstName}>
          <Input
            id="reg-first"
            value={form.firstName}
            invalid={Boolean(fieldErrors.firstName)}
            onChange={update('firstName')}
            autoComplete="given-name"
            required
          />
        </FormField>
        <FormField id="reg-last" label="Last name" required error={fieldErrors.lastName}>
          <Input
            id="reg-last"
            value={form.lastName}
            invalid={Boolean(fieldErrors.lastName)}
            onChange={update('lastName')}
            autoComplete="family-name"
            required
          />
        </FormField>
        <FormField id="reg-email" label="Email" required error={fieldErrors.email}>
          <Input
            id="reg-email"
            type="email"
            value={form.email}
            invalid={Boolean(fieldErrors.email)}
            onChange={update('email')}
            autoComplete="email"
            required
          />
        </FormField>
        <FormField
          id="reg-password"
          label="Password"
          required
          hint="At least 8 characters."
          error={fieldErrors.password}
        >
          <Input
            id="reg-password"
            type="password"
            value={form.password}
            invalid={Boolean(fieldErrors.password)}
            onChange={update('password')}
            autoComplete="new-password"
            minLength={8}
            required
          />
        </FormField>
        <FormField id="reg-phone" label="Phone number" error={fieldErrors.phoneNumber}>
          <Input
            id="reg-phone"
            value={form.phoneNumber}
            invalid={Boolean(fieldErrors.phoneNumber)}
            onChange={update('phoneNumber')}
            autoComplete="tel"
          />
        </FormField>
        <Button type="submit" loading={submitting} block>
          Create account
        </Button>
      </form>
      <p style={{ marginTop: 'var(--space-4)' }}>
        Already registered? <Link to="/login">Log in</Link>
      </p>
    </div>
  )
}
