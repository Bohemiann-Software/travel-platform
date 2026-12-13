import { useState } from 'react'
import { ApiError } from '../api/client'
import type { UpdateProfileRequest, UserResponse } from '../api/types'
import { useAuth } from '../auth/auth-context'
import { Button, ErrorMessage, FormField, Input, useToast } from '../components'

interface ProfileFormState {
  firstName: string
  lastName: string
  phoneNumber: string
  identityNumber: string
  address: string
  city: string
  country: string
}

function toFormState(user: UserResponse): ProfileFormState {
  return {
    firstName: user.firstName ?? '',
    lastName: user.lastName ?? '',
    phoneNumber: user.phoneNumber ?? '',
    identityNumber: user.identityNumber ?? '',
    address: user.address ?? '',
    city: user.city ?? '',
    country: user.country ?? '',
  }
}

export function ProfileForm({
  user,
  requireBillingFields = false,
  submitLabel = 'Save profile',
  showEmail = false,
  stacked = false,
  idPrefix = 'profile',
  onSaved,
}: {
  user: UserResponse
  requireBillingFields?: boolean
  submitLabel?: string
  showEmail?: boolean
  stacked?: boolean
  idPrefix?: string
  onSaved?: (updated: UserResponse) => void
}) {
  const { updateProfile } = useAuth()
  const { showToast } = useToast()

  const [form, setForm] = useState<ProfileFormState>(() => toFormState(user))
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const update =
    (key: keyof ProfileFormState) => (event: React.ChangeEvent<HTMLInputElement>) => {
      setForm((current) => ({ ...current, [key]: event.target.value }))
      setFieldErrors((current) => {
        if (!current[key]) return current
        const next = { ...current }
        delete next[key]
        return next
      })
    }

  const validateClient = (): Record<string, string> => {
    const errors: Record<string, string> = {}
    if (!form.firstName.trim()) errors.firstName = 'First name is required'
    if (!form.lastName.trim()) errors.lastName = 'Last name is required'
    if (requireBillingFields) {
      if (!form.phoneNumber.trim()) errors.phoneNumber = 'Phone number is required for payment'
      if (!form.identityNumber.trim())
        errors.identityNumber = 'Identity number is required for payment'
      if (!form.address.trim()) errors.address = 'Address is required for payment'
      if (!form.city.trim()) errors.city = 'City is required for payment'
      if (!form.country.trim()) errors.country = 'Country is required for payment'
    }
    return errors
  }

  const onSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError(null)
    const clientErrors = validateClient()
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors)
      return
    }

    setFieldErrors({})
    setSubmitting(true)
    try {
      const payload: UpdateProfileRequest = {
        firstName: form.firstName.trim(),
        lastName: form.lastName.trim(),
        phoneNumber: form.phoneNumber.trim() || undefined,
        identityNumber: form.identityNumber.trim() || undefined,
        address: form.address.trim() || undefined,
        city: form.city.trim() || undefined,
        country: form.country.trim() || undefined,
      }
      const updated = await updateProfile(payload)
      setForm(toFormState(updated))
      showToast('Profile details saved.', 'success')
      onSaved?.(updated)
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fieldErrors)
        setFormError(Object.keys(cause.fieldErrors).length > 0 ? null : cause.message)
      } else {
        setFormError('Could not save your profile. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate>
      {formError ? <ErrorMessage message={formError} /> : null}
      {showEmail ? (
        <FormField id={`${idPrefix}-email`} label="Email" hint="Used to sign in and receive receipts.">
          <Input id={`${idPrefix}-email`} type="email" value={user.email} disabled readOnly />
        </FormField>
      ) : null}

      <div className={stacked ? undefined : 'grid'} style={stacked ? undefined : { ['--grid-columns' as string]: 2 }}>
        <FormField
          id={`${idPrefix}-first-name`}
          label="First name"
          required
          error={fieldErrors.firstName}
        >
          <Input
            id={`${idPrefix}-first-name`}
            value={form.firstName}
            invalid={Boolean(fieldErrors.firstName)}
            onChange={update('firstName')}
            autoComplete="given-name"
            maxLength={60}
            required
          />
        </FormField>

        <FormField
          id={`${idPrefix}-last-name`}
          label="Last name"
          required
          error={fieldErrors.lastName}
        >
          <Input
            id={`${idPrefix}-last-name`}
            value={form.lastName}
            invalid={Boolean(fieldErrors.lastName)}
            onChange={update('lastName')}
            autoComplete="family-name"
            maxLength={60}
            required
          />
        </FormField>
      </div>

      <div className={stacked ? undefined : 'grid'} style={stacked ? undefined : { ['--grid-columns' as string]: 2 }}>
        <FormField
          id={`${idPrefix}-phone`}
          label="Phone number"
          required={requireBillingFields}
          hint="Required before checkout payment."
          error={fieldErrors.phoneNumber}
        >
          <Input
            id={`${idPrefix}-phone`}
            value={form.phoneNumber}
            invalid={Boolean(fieldErrors.phoneNumber)}
            onChange={update('phoneNumber')}
            autoComplete="tel"
            maxLength={30}
            required={requireBillingFields}
          />
        </FormField>

        <FormField
          id={`${idPrefix}-identity`}
          label="Identity number"
          required={requireBillingFields}
          hint="National ID or passport number required by iyzico."
          error={fieldErrors.identityNumber}
        >
          <Input
            id={`${idPrefix}-identity`}
            value={form.identityNumber}
            invalid={Boolean(fieldErrors.identityNumber)}
            onChange={update('identityNumber')}
            maxLength={32}
            required={requireBillingFields}
          />
        </FormField>
      </div>

      <FormField
        id={`${idPrefix}-address`}
        label="Address"
        required={requireBillingFields}
        error={fieldErrors.address}
      >
        <Input
          id={`${idPrefix}-address`}
          value={form.address}
          invalid={Boolean(fieldErrors.address)}
          onChange={update('address')}
          autoComplete="street-address"
          maxLength={255}
          required={requireBillingFields}
        />
      </FormField>

      <div className={stacked ? undefined : 'grid'} style={stacked ? undefined : { ['--grid-columns' as string]: 2 }}>
        <FormField
          id={`${idPrefix}-city`}
          label="City"
          required={requireBillingFields}
          error={fieldErrors.city}
        >
          <Input
            id={`${idPrefix}-city`}
            value={form.city}
            invalid={Boolean(fieldErrors.city)}
            onChange={update('city')}
            autoComplete="address-level2"
            maxLength={100}
            required={requireBillingFields}
          />
        </FormField>

        <FormField
          id={`${idPrefix}-country`}
          label="Country"
          required={requireBillingFields}
          error={fieldErrors.country}
        >
          <Input
            id={`${idPrefix}-country`}
            value={form.country}
            invalid={Boolean(fieldErrors.country)}
            onChange={update('country')}
            autoComplete="country-name"
            maxLength={100}
            required={requireBillingFields}
          />
        </FormField>
      </div>

      <Button type="submit" variant="accent" loading={submitting} block={stacked}>
        {submitLabel}
      </Button>
    </form>
  )
}
