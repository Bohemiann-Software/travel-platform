import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { isPaymentProfileComplete } from '../api/types'
import { useAuth } from '../auth/auth-context'
import { Badge, PageHeader, Skeleton } from '../components'
import { ProfileForm } from './ProfileForm'
import { OriginCountrySetting } from './packages/OriginCountryPicker'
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
  const newAccount = Boolean((useLocation().state as { newAccount?: boolean } | null)?.newAccount)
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
          ) : newAccount ? (
            <Link className="btn btn--secondary btn--sm" to="/">
              Skip for now
            </Link>
          ) : undefined
        }
      />

      <ProfileSections key={user.id} onPreferencesSaved={newAccount ? () => navigate('/', { replace: true }) : undefined}>
        <ProfileForm
          user={user}
          showEmail
          layout="split"
          submitLabel="Save profile"
          billingBadge={
            <Badge tone={readyForPayment ? 'success' : 'warning'}>
              {readyForPayment ? 'Ready for checkout' : 'Billing details incomplete'}
            </Badge>
          }
          actionsNote="Changes from both panels are saved together to your account."
          onSaved={(updated) => {
            if (nextPath && isPaymentProfileComplete(updated)) {
              navigate(nextPath, { replace: true })
            }
          }}
        />
        <OriginCountrySetting />
      </ProfileSections>
    </>
  )
}
