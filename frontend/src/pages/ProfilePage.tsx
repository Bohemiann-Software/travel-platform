import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { isPaymentProfileComplete } from '../api/types'
import { useAuth } from '../auth/auth-context'
import { Badge, Card, PageHeader, Skeleton } from '../components'
import { ProfileForm } from './ProfileForm'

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
    <>
      <PageHeader
        title="My profile"
        subtitle="Account data and billing details required at checkout"
        actions={
          <Badge tone={readyForPayment ? 'success' : 'warning'}>
            {readyForPayment ? 'Ready for checkout' : 'Billing details incomplete'}
          </Badge>
        }
      />

      {nextPath ? (
        <p style={{ marginBottom: 'var(--space-4)' }}>
          <Link to={nextPath}>Back to checkout</Link>
        </p>
      ) : null}

      <div className="container--narrow">
        <Card
          header={
            <>
              <h2>Personal &amp; billing details</h2>
              <p className="field__hint" style={{ margin: 0 }}>
                To pay via iyzico Checkout Form, please fill in your phone number, identity number,
                address, city, and country. You can save partial changes anytime.
              </p>
            </>
          }
        >
          <ProfileForm
            key={user.id}
            user={user}
            showEmail
            submitLabel="Save profile"
            onSaved={(updated) => {
              if (nextPath && isPaymentProfileComplete(updated)) {
                navigate(nextPath, { replace: true })
              }
            }}
          />
        </Card>
      </div>
    </>
  )
}
