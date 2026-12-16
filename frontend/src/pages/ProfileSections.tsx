import { useState, type ComponentProps } from 'react'
import { getPreferences } from '../api/preferences'
import { AuthShell, ErrorMessage, Skeleton, Tabs } from '../components'
import { useAsync } from '../hooks/useAsync'
import { TravelPreferencesForm } from './TravelPreferencesForm'
import './profile-sections.css'

const sections = [
  { id: 'account', label: 'Account' },
  { id: 'preferences', label: 'Travel preferences' },
]

/** Keep both drafts mounted, but skip the preference request for billing-only visits. */
export function ProfileSections({ children, subtitle, ...shell }: ComponentProps<typeof AuthShell>) {
  const [active, setActive] = useState('account')
  const [opened, setOpened] = useState(false)
  const { data, loading, error, reload } = useAsync(getPreferences, [], { enabled: opened })

  function selectTab(id: string) {
    setActive(id)
    if (id === 'preferences') setOpened(true)
  }

  return (
    <AuthShell
      {...shell}
      subtitle={active === 'account' ? subtitle : 'Personalize your hotel and package recommendations'}
    >
      <div className="profile-sections">
        <Tabs items={sections} active={active} onChange={selectTab} label="Profile sections" />
        <div role="tabpanel" id="panel-account" aria-labelledby="tab-account" hidden={active !== 'account'}>
          {children}
        </div>
        <div
          role="tabpanel"
          id="panel-preferences"
          aria-labelledby="tab-preferences"
          hidden={active !== 'preferences'}
          aria-busy={loading}
        >
          {loading && <Skeleton lines={6} height={18} />}
          {error && <ErrorMessage message={error} onRetry={reload} />}
          {data && <TravelPreferencesForm initial={data} />}
        </div>
      </div>
    </AuthShell>
  )
}
