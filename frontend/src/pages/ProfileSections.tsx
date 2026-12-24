import { useState, type ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'
import { getPreferences } from '../api/preferences'
import { Card, ErrorMessage, Skeleton, Tabs } from '../components'
import { useAsync } from '../hooks/useAsync'
import { TravelPreferencesForm } from './TravelPreferencesForm'
import './profile-sections.css'

const sections = [
  { id: 'account', label: 'Account' },
  { id: 'preferences', label: 'Travel preferences' },
]

/** Keep both drafts mounted, but skip the preference request for billing-only visits. */
export function ProfileSections({
  children,
  onPreferencesSaved,
}: {
  children: ReactNode
  onPreferencesSaved?: () => void
}) {
  const [params, setParams] = useSearchParams()
  const active = params.get('tab') === 'preferences' ? 'preferences' : 'account'
  const [opened, setOpened] = useState(active === 'preferences')
  const { data, loading, error, reload } = useAsync(getPreferences, [], { enabled: opened })

  function selectTab(id: string) {
    const next = new URLSearchParams(params)
    if (id === 'preferences') next.set('tab', id)
    else next.delete('tab')
    setParams(next, { replace: true })
    if (id === 'preferences') setOpened(true)
  }

  return (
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
        {data && <Card><TravelPreferencesForm initial={data} onSaved={onPreferencesSaved} /></Card>}
      </div>
    </div>
  )
}
