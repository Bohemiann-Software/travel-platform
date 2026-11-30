import { useState } from 'react'
import type { ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { getHealth } from '../api/health'
import { getApiBaseUrl } from '../api/client'
import { useAuth } from '../auth/auth-context'
import { useAsync } from '../hooks/useAsync'
import {
  Badge,
  DateInput,
  FormField,
  Input,
  NumberStepper,
  SearchBar,
  Select,
  Spinner,
} from '../components'

const TABS = [
  { id: 'flights', label: 'Flights' },
  { id: 'hotels', label: 'Hotels' },
  { id: 'packages', label: 'Packages' },
]

const SUBMIT_LABEL: Record<string, string> = {
  flights: 'Search flights',
  hotels: 'Search hotels',
  packages: 'Show packages',
}

const NIGHT_OPTIONS = [
  { value: '', label: 'Any length' },
  { value: '2', label: '2 nights' },
  { value: '3', label: '3 nights' },
  { value: '5', label: '5 nights' },
  { value: '7', label: '7 nights or more' },
]

/**
 * Home page, built to screen 02 of the design flow: the yellow band with
 * "Where to next?" and the three searches, then the trip the traveller is
 * about to take, the packages leaving soon and the rail of suggestions.
 *
 * Only the search is wired, and that is on purpose. The three panels below it
 * are fed by endpoints that belong to other activities and do not exist yet
 * (the gaps listed in docs/ui/flow/README.md), so each one states which
 * activity fills it instead of showing invented rows. The member who builds
 * that endpoint replaces the panel; the layout around it is already right.
 *
 * The page also reports the backend health, which is the completion condition
 * of WBS-13.6: the Vite app calls the health endpoint.
 */
export function HomePage() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()
  const [tab, setTab] = useState('hotels')
  const [origin, setOrigin] = useState('')
  const [destination, setDestination] = useState('')
  const [checkIn, setCheckIn] = useState('')
  const [checkOut, setCheckOut] = useState('')
  const [travellers, setTravellers] = useState(1)
  const [nights, setNights] = useState('')
  const health = useAsync(getHealth, [])

  const submit = () => {
    const params = new URLSearchParams()
    if (tab === 'flights') {
      if (origin) params.set('from', origin)
      if (destination) params.set('to', destination)
      if (checkIn) params.set('depart', checkIn)
      if (checkOut) params.set('return', checkOut)
      params.set('travellers', String(travellers))
    } else if (tab === 'hotels') {
      if (destination) params.set('city', destination)
      if (checkIn) params.set('checkIn', checkIn)
      if (checkOut) params.set('checkOut', checkOut)
      params.set('guests', String(travellers))
    } else {
      if (destination) params.set('destination', destination)
      if (nights) params.set('nights', nights)
    }
    navigate(`/${tab}?${params.toString()}`)
  }

  const destinationLabel = tab === 'flights' ? 'To' : tab === 'hotels' ? 'City' : 'Destination'

  return (
    <>
      <section className="hero" aria-labelledby="hero-title">
        <h1 id="hero-title" className="hero__title">
          Where to next?
        </h1>

        <SearchBar
          tone="band"
          tabs={TABS}
          activeTab={tab}
          onTabChange={setTab}
          onSubmit={submit}
          submitLabel={SUBMIT_LABEL[tab]}
        >
          {tab === 'flights' ? (
            <FormField id="home-origin" label="From">
              <Input
                id="home-origin"
                value={origin}
                placeholder="Istanbul (IST)"
                onChange={(event) => setOrigin(event.target.value)}
              />
            </FormField>
          ) : null}

          <FormField id="home-destination" label={destinationLabel}>
            <Input
              id="home-destination"
              value={destination}
              placeholder={tab === 'flights' ? 'Lisbon (LIS)' : 'Istanbul'}
              onChange={(event) => setDestination(event.target.value)}
            />
          </FormField>

          {tab === 'packages' ? (
            <FormField id="home-nights" label="Nights">
              <Select
                id="home-nights"
                options={NIGHT_OPTIONS}
                value={nights}
                onChange={(event) => setNights(event.target.value)}
              />
            </FormField>
          ) : (
            <>
              <FormField id="home-checkin" label={tab === 'flights' ? 'Depart' : 'Check-in'}>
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
              <NumberStepper
                label={tab === 'flights' ? 'Travellers' : 'Guests'}
                value={travellers}
                min={1}
                max={9}
                onChange={setTravellers}
              />
            </>
          )}
        </SearchBar>
      </section>

      <div className="home-grid">
        <div className="home-grid__main">
          <HomePanel
            title="Your next trip"
            link={isAuthenticated ? { to: '/trips', label: 'Open planner' } : undefined}
            owner="WBS-5.2 · Cumali Sarı"
            screen="06-itinerary-planner.jpeg"
          >
            {isAuthenticated
              ? `The day strip of the trip that starts next${
                  user?.firstName ? `, ${user.firstName}` : ''
                }, with each item and whether it is confirmed, planned or waiting for payment. It needs the trip endpoint of the planner.`
              : 'Trips appear here once you are signed in.'}
          </HomePanel>

          <HomePanel
            title="Packages leaving soon"
            link={{ to: '/packages', label: 'All packages' }}
            owner="WBS-4.2 · Cumali Sarı"
            screen="05-packages-list.jpeg"
          >
            The next departures with their nights, rating and price from, as one table. It needs
            the package list endpoint, sorted by the soonest departure.
          </HomePanel>
        </div>

        <HomePanel
          as="aside"
          title="Picked for you"
          owner="WBS-8.1 · Deniz Sipahi"
          screen="02-home-and-search.jpeg"
        >
          Stays and packages close to what was booked before. Until the recommendation endpoint
          exists, the flow says to show the most popular stays instead.
        </HomePanel>
      </div>

      <section className="home-health" aria-labelledby="backend-status">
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

/**
 * One panel of the home page: the heading and its link on one line, as the
 * flow draws them, and the body below. While the endpoint behind a panel is
 * missing, the body says who is building it and which screen it follows, so
 * nobody has to open a document to find out.
 */
function HomePanel({
  as: Tag = 'section',
  title,
  link,
  owner,
  screen,
  children,
}: {
  as?: 'section' | 'aside'
  title: string
  link?: { to: string; label: string }
  owner: string
  screen: string
  children: ReactNode
}) {
  return (
    <Tag className="home-panel">
      <div className="home-panel__head">
        <h2 className="home-panel__title">{title}</h2>
        {link ? <Link to={link.to}>{link.label}</Link> : null}
      </div>
      <p className="home-panel__body">{children}</p>
      <p className="home-panel__owner">
        {owner} · <code>docs/ui/flow/{screen}</code>
      </p>
    </Tag>
  )
}
