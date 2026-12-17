import { useState } from 'react'
import type { ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { getHealth } from '../api/health'
import { getApiBaseUrl } from '../api/client'
import { searchPackages, type PackageResponse } from '../api/packages'
import { getTrips } from '../api/trips'
import { useAuth } from '../auth/auth-context'
import { useAsync } from '../hooks/useAsync'
import { Recommendations } from './recommendations/Recommendations'
import {
  Badge,
  DateInput,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  NumberStepper,
  PriceTag,
  RatingSummary,
  SearchBar,
  Select,
  Skeleton,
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

interface PackageDeparturePreview {
  packageItem: PackageResponse
  departureDate: string
  remainingCapacity?: number | null
}

function todayInIstanbul(): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Europe/Istanbul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date())
  const value = (type: string) => parts.find((part) => part.type === type)?.value
  return `${value('year')}-${value('month')}-${value('day')}`
}

function formatDate(value: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${value}T00:00:00Z`))
}

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

function getUpcomingDepartures(packages: PackageResponse[], today: string): PackageDeparturePreview[] {
  return packages
    .flatMap((packageItem) =>
      (packageItem.departures ?? [])
        .filter(
          (departure) =>
            departure.departureDate >= today && departure.remainingCapacity !== 0,
        )
        .map((departure) => ({
          packageItem,
          departureDate: departure.departureDate,
          remainingCapacity: departure.remainingCapacity,
        })),
    )
    .sort((first, second) => first.departureDate.localeCompare(second.departureDate))
    .slice(0, 4)
}

/**
 * Home page, built to screen 02 of the design flow: the yellow band with
 * "Where to next?" and the three searches, then the trip the traveller is
 * about to take, the packages leaving soon and the rail of suggestions.
 *
 * The recommendations rail loads separately from search and the trip panels.
 *
 * The page also reports the backend health, which is the completion condition
 * of WBS-13.6: the Vite app calls the health endpoint.
 */
export function HomePage() {
  const navigate = useNavigate()
  const { isAuthenticated, status } = useAuth()
  const [tab, setTab] = useState('hotels')
  const [origin, setOrigin] = useState('')
  const [destination, setDestination] = useState('')
  const [checkIn, setCheckIn] = useState('')
  const [checkOut, setCheckOut] = useState('')
  const [travellers, setTravellers] = useState(1)
  const [nights, setNights] = useState('')
  const health = useAsync(getHealth, [])
  const trips = useAsync(() => getTrips(), [], { enabled: isAuthenticated })
  const packages = useAsync(() => searchPackages(), [])
  const today = todayInIstanbul()
  const nextTrip = (trips.data ?? [])
    .filter((trip) => trip.endDate >= today)
    .sort((first, second) => first.startDate.localeCompare(second.startDate))[0]
  const upcomingDepartures = getUpcomingDepartures(packages.data ?? [], today)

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
            link={
              isAuthenticated
                ? { to: '/trips', label: 'Open planner' }
                : status === 'anonymous'
                  ? { to: '/login', label: 'Sign in' }
                  : undefined
            }
            loading={trips.loading}
          >
            {status === 'loading' ? null : !isAuthenticated ? (
              <p>Sign in to see your upcoming trips.</p>
            ) : trips.error ? (
              <ErrorMessage message={trips.error} onRetry={trips.reload} />
            ) : trips.loading ? (
              <Skeleton lines={3} height={18} />
            ) : nextTrip ? (
              <div className="home-trip">
                <h3>
                  <Link to={`/trips/${nextTrip.id}`}>{nextTrip.title}</Link>
                </h3>
                <p>
                  {nextTrip.destination} ·{' '}
                  <time dateTime={nextTrip.startDate}>{formatDate(nextTrip.startDate)}</time>
                  {' – '}
                  <time dateTime={nextTrip.endDate}>{formatDate(nextTrip.endDate)}</time>
                </p>
                <p>
                  {nextTrip.days.length} planned{' '}
                  {nextTrip.days.length === 1 ? 'day' : 'days'} ·{' '}
                  {nextTrip.days.reduce((total, day) => total + day.items.length, 0)} itinerary{' '}
                  items
                </p>
                {nextTrip.days.some((day) => day.items.length > 0) ? (
                  <ul className="home-trip__items" aria-label="Trip itinerary preview">
                    {nextTrip.days
                      .flatMap((day) =>
                        day.items.map((item) => ({
                          dayNumber: day.dayNumber,
                          item,
                        })),
                      )
                      .slice(0, 3)
                      .map(({ dayNumber, item }) => (
                        <li key={`${dayNumber}-${item.id}`}>
                          Day {dayNumber} · {item.title || item.itemType.toLowerCase()}
                        </li>
                      ))}
                  </ul>
                ) : (
                  <p>No itinerary items added yet.</p>
                )}
              </div>
            ) : (
              <EmptyState
                title="No upcoming trips"
                description="Start planning your next getaway."
                action={
                  <Link className="btn btn--accent" to="/trips">
                    Plan a trip
                  </Link>
                }
              />
            )}
          </HomePanel>

          <HomePanel
            title="Packages leaving soon"
            link={{ to: '/packages', label: 'All packages' }}
            loading={packages.loading}
          >
            {packages.error ? (
              <ErrorMessage message={packages.error} onRetry={packages.reload} />
            ) : packages.loading ? (
              <Skeleton lines={4} height={18} />
            ) : upcomingDepartures.length === 0 ? (
              <EmptyState
                title="No upcoming departures"
                description="Check all packages for other travel options."
                action={
                  <Link className="btn btn--secondary" to="/packages">
                    Browse packages
                  </Link>
                }
              />
            ) : (
              <ol className="home-package-list">
                {upcomingDepartures.map(({ packageItem, departureDate, remainingCapacity }) => {
                  const packageNightsCount = packageNights(packageItem)
                  return (
                    <li
                      className="home-package-list__item"
                      key={`${packageItem.id}-${departureDate}`}
                    >
                      <Link
                        className="home-package-list__name"
                        to={`/packages/${packageItem.id}?departure=${departureDate}`}
                      >
                        {packageItem.title}
                      </Link>
                      <span>{packageItem.destination}</span>
                      <span>
                        <time dateTime={departureDate}>{formatDate(departureDate)}</time>
                        {' · '}
                        {packageNightsCount} {packageNightsCount === 1 ? 'night' : 'nights'}
                      </span>
                      <RatingSummary
                        average={packageItem.ourRating?.average ?? null}
                        count={packageItem.ourRating?.count}
                      />
                      <PriceTag
                        amount={packageItem.pricePerPerson}
                        currency={packageItem.currency}
                        unit="per person"
                      />
                      <span className="home-package-list__availability">
                        {remainingCapacity == null
                          ? 'Availability to be confirmed'
                          : `${remainingCapacity} ${
                              remainingCapacity === 1 ? 'place' : 'places'
                            } left`}
                      </span>
                    </li>
                  )
                })}
              </ol>
            )}
          </HomePanel>
        </div>

        <aside aria-label="Travel recommendations">
          <Recommendations />
        </aside>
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

/** One home panel with a heading, optional navigation link and live content. */
function HomePanel({
  title,
  link,
  loading,
  children,
}: {
  title: string
  link?: { to: string; label: string }
  loading?: boolean
  children: ReactNode
}) {
  return (
    <section className="home-panel" aria-label={title} aria-busy={loading}>
      <div className="home-panel__head">
        <h2 className="home-panel__title">{title}</h2>
        {link ? <Link to={link.to}>{link.label}</Link> : null}
      </div>
      <div className="home-panel__body">{children}</div>
    </section>
  )
}
