import { useNavigate, useSearchParams } from 'react-router-dom'
import { isPaymentProfileComplete } from '../api/types'
import { useAuth } from '../auth/auth-context'
import { Badge, PageHeader, Skeleton } from '../components'
import { ProfileForm } from './ProfileForm'
import { ProfileSections } from './ProfileSections'

function safeInternalPath(value: string | null): string | null {
  if (!value || !value.startsWith('/') || value.startsWith('//')) return null
  return value
}

/**
 * Traveller profile (FR-05): view and edit account & iyzico buyer/billing details.
 */
export function ProfilePage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const nextPath = safeInternalPath(searchParams.get('next'))

  if (!user) {
    return (
      <>
        <PageHeader title="My profile" subtitle="Loading your account…" />
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  const readyForPayment = isPaymentProfileComplete(user)

  return (
    <ProfileSections
      key={user.id}
      title="My profile"
      subtitle="Account data and billing details required at checkout"
      switchLink={
        nextPath
          ? {
              prompt: 'Ready to return?',
              to: nextPath,
              label: 'Back to checkout',
            }
          : undefined
      }
    >
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 'var(--space-2)',
          flexWrap: 'wrap',
          marginBottom: 'var(--space-3)',
        }}
      >
        <h2 style={{ margin: 0 }}>Personal &amp; billing details</h2>
        <Badge tone={readyForPayment ? 'success' : 'warning'}>
          {readyForPayment ? 'Ready for checkout' : 'Billing details incomplete'}
        </Badge>
      </div>

      <p className="field__hint" style={{ marginTop: 0, marginBottom: 'var(--space-4)' }}>
        To pay via iyzico Checkout Form, please fill in your phone number, identity number,
        address, city, and country. You can save partial changes anytime.
      </p>

      <ProfileForm
        key={user.id}
        user={user}
        showEmail
        stacked
        submitLabel="Save profile"
        onSaved={(updated) => {
          if (nextPath && isPaymentProfileComplete(updated)) {
            navigate(nextPath, { replace: true })
          }
        }}
      />
    </ProfileSections>
  )
}
