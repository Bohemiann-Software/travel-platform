import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { isPaymentProfileComplete } from '../api/types'
import { useAuth } from '../auth/auth-context'
import { Badge, PageHeader, Skeleton } from '../components'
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
        subtitle={`${user.firstName} ${user.lastName} · ${user.email}`}
        actions={
          nextPath ? (
            <Link className="btn btn--secondary btn--sm" to={nextPath}>
              Back to checkout
            </Link>
          ) : undefined
        }
      />

      <ProfileForm
        key={user.id}
        user={user}
        showEmail
        layout="split"
        submitLabel="Save profile"
        billingBadge={
          <Badge tone={readyForPayment ? 'success' : 'warning'}>
            {readyForPayment ? 'Ready for checkout' : 'Billing details incomplete'}
          </Badge>
        }
        accountFooter={
          <nav className="profile-links" aria-label="Account shortcuts">
            <Link to="/bookings">My bookings</Link>
            <Link to="/trips">My trips</Link>
            <Link to="/forgot-password">Reset password</Link>
          </nav>
        }
        actionsNote="Changes from both panels are saved together to your account."
        onSaved={(updated) => {
          if (nextPath && isPaymentProfileComplete(updated)) {
            navigate(nextPath, { replace: true })
          }
        }}
      />
    </>
  )
}
