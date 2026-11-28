import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getHealth } from '../api/health'
import { getApiBaseUrl } from '../api/client'
import { useAsync } from '../hooks/useAsync'
import {
  Badge,
  DateInput,
  FormField,
  Input,
  PageHeader,
  SearchBar,
  Spinner,
} from '../components'

const TABS = [
  { id: 'flights', label: 'Flights' },
  { id: 'hotels', label: 'Hotels' },
  { id: 'packages', label: 'Packages' },
]

/**
 * Landing page (Figure 2). It also renders the backend health status, which is
 * the completion condition of WBS-13.6: the Vite app calls the health endpoint.
 */
export function HomePage() {
  const navigate = useNavigate()
  const [tab, setTab] = useState('hotels')
  const [destination, setDestination] = useState('')
  const [checkIn, setCheckIn] = useState('')
  const [checkOut, setCheckOut] = useState('')
  const health = useAsync(getHealth, [])

  const submit = () => {
    const params = new URLSearchParams()
    if (destination) params.set(tab === 'flights' ? 'to' : 'city', destination)
    if (tab !== 'packages') {
      if (checkIn) params.set(tab === 'flights' ? 'depart' : 'checkIn', checkIn)
      if (checkOut) params.set(tab === 'flights' ? 'return' : 'checkOut', checkOut)
    }
    navigate(`/${tab}?${params.toString()}`)
  }

  return (
    <>
      <PageHeader
        title="Plan the whole trip in one place"
        subtitle="Compare flights and hotels, browse ready-made packages, build a day-by-day plan and book online."
      />

      <SearchBar tabs={TABS} activeTab={tab} onTabChange={setTab} onSubmit={submit}>
        <FormField id="home-destination" label={tab === 'flights' ? 'Destination' : 'City'}>
          <Input
            id="home-destination"
            value={destination}
            placeholder={tab === 'flights' ? 'LHR' : 'Istanbul'}
            onChange={(event) => setDestination(event.target.value)}
          />
        </FormField>
        {tab === 'packages' ? null : (
          <>
            <FormField id="home-checkin" label={tab === 'flights' ? 'Departure' : 'Check-in'}>
              <DateInput
                id="home-checkin"
                value={checkIn}
                onChange={(event) => setCheckIn(event.target.value)}
              />
            </FormField>
            <FormField id="home-checkout" label={tab === 'flights' ? 'Return' : 'Check-out'}>
              <DateInput
                id="home-checkout"
                value={checkOut}
                min={checkIn || undefined}
                onChange={(event) => setCheckOut(event.target.value)}
              />
            </FormField>
          </>
        )}
      </SearchBar>

      <section aria-labelledby="backend-status" style={{ marginTop: 'var(--space-6)' }}>
        <h2 id="backend-status">Backend status</h2>
        <p>
          API: <code>{getApiBaseUrl()}</code>
        </p>
        {health.loading ? <Spinner label="Checking the backend" /> : null}
        {health.error ? <Badge tone="danger">Backend unreachable — {health.error}</Badge> : null}
        {health.data ? (
          <Badge tone="success">
            {health.data.service} {health.data.version} — {health.data.status}
          </Badge>
        ) : null}
      </section>
    </>
  )
}
