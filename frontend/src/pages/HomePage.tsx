import { useState } from 'react'
import { Link } from 'react-router-dom'
import { listBookings, type Booking } from '../api/bookings'
import { ApiError } from '../api/client'
import { getPackageById, isSoldOut, searchPackages, withStartingFlight, type PackageResponse } from '../api/packages'
import { countryName, packagesFrom, useOriginCountry } from '../lib/origin-country'
import { getPreferences, type TravelPreferences } from '../api/preferences'
import { getRecommendations } from '../api/recommendations'
import { useAuth } from '../auth/auth-context'
import { useAsync } from '../hooks/useAsync'
import { EmptyState, ErrorMessage, Skeleton } from '../components'
import { PackageRow } from './landing/LandingPage'
import { bookingFlights } from './packages/package-booking-flights'
import { getPackage } from './plan/saved-packages'
import { bookingSource, savedPackageSource, type CalendarSource } from './home/calendar-entries'
import { listCalendar } from './home/calendar-store'
import {
  addDays,
  daysBetween,
  entriesForDay,
  parseDay,
  pickTrip,
  todayInIstanbul,
  type DayEntry,
} from './home/trip-week'
import './home/home-prefs-bar.css'

const WEEK = 7
const ICON: Record<DayEntry['kind'], string> = { flight: '✈', hotel: '🏨', activity: '★' }

function weekday(date: string): string {
  return new Intl.DateTimeFormat('en-GB', { weekday: 'short', timeZone: 'UTC' }).format(parseDay(date))
}

function longDate(date: string): string {
  return new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(
    parseDay(date),
  )
}

function shortDate(date: string): string {
  return new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' }).format(parseDay(date))
}

function dayNumber(date: string): string {
  return String(Number(date.slice(8, 10)))
}

/** The big bar at the top. It only sends the traveller to the search page. */
function WhereTo() {
  return (
    <Link className="home-where" to="/search">
      <span className="home-where__q">Where to?</span>
      <span className="home-where__hint">City, airport or country</span>
      <span className="home-where__go" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="2.4">
          <path d="M5 12h14M13 6l6 6-6 6" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </span>
    </Link>
  )
}

/** The holiday the traveller has booked: a week at a time, and the plan of the chosen day beside it. */
function TripWeek({
  trip,
  sources,
  today,
}: {
  /** The package holiday the traveller has booked, when there is one. */
  trip: { packageItem: PackageResponse; start: string; end: string } | null
  /** The bookings and kept packages the traveller put on the calendar. */
  sources: CalendarSource[]
  today: string
}) {
  const packageItem = trip?.packageItem ?? null
  const start = trip?.start ?? today
  const end = trip?.end ?? today
  const totalDays = trip ? daysBetween(start, end) + 1 : 0
  const [offset, setOffset] = useState(0)
  const [picked, setPicked] = useState<string | null>(null)

  // the week opens on today, for everyone: a holiday that is further away is reached with the arrows
  const weekStart = addDays(today, offset * WEEK)
  const days = Array.from({ length: WEEK }, (_, index) => addDays(weekStart, index))
  const selected = picked && days.includes(picked) ? picked : days.includes(today) ? today : days[0]
  const entriesOn = (date: string): DayEntry[] =>
    [
      ...(trip ? entriesForDay(trip.packageItem, start, end, date) : []),
      ...sources.flatMap((source) => source.entriesOn(date)),
    ].sort((first, second) => (first.time ?? '99').localeCompare(second.time ?? '99'))
  const plan = entriesOn(selected)
  const selectedDayNumber = daysBetween(start, selected) + 1
  const insideTrip = trip !== null && selectedDayNumber >= 1 && selectedDayNumber <= totalDays

  const move = (step: number) => {
    setOffset((current) => current + step)
    setPicked(null)
  }

  return (
    <div className="home-trip-card">
      <section className="home-week" aria-labelledby="home-week-title">
        <div className="home-week__head">
          <div>
            <p className="home-week__eyebrow">
              {packageItem ? `Your trip · ${packageItem.title}` : 'Your calendar'}
              {insideTrip ? ` · Day ${selectedDayNumber} of ${totalDays}` : ''}
            </p>
            <h2 id="home-week-title">Your week</h2>
            <p className="home-week__range">
              {shortDate(days[0])} – {shortDate(days[WEEK - 1])}
            </p>
          </div>
          <div className="home-week__nav">
            {offset !== 0 ? (
              <button type="button" className="home-week__today" onClick={() => move(-offset)}>
                Back to today
              </button>
            ) : null}
            <button
              type="button"
              className="home-week__arrow"
              aria-label="Previous week"
              onClick={() => move(-1)}
            >
              ‹
            </button>
            <button
              type="button"
              className="home-week__arrow"
              aria-label="Next week"
              onClick={() => move(1)}
            >
              ›
            </button>
          </div>
        </div>
        <ol className="home-week__days">
          {days.map((date) => {
            const entries = entriesOn(date)
            const free = (!trip || date < start || date > end) && entries.length === 0
            return (
              <li key={date}>
                <button
                  type="button"
                  className={`home-day${date === selected ? ' is-selected' : ''}${free ? ' is-free' : ''}${
                    date === today ? ' is-today' : ''
                  }`}
                  aria-pressed={date === selected}
                  aria-label={`${longDate(date)}${date === today ? ', today' : ''}`}
                  onClick={() => setPicked(date)}
                >
                  <span className="home-day__weekday">{weekday(date)}</span>
                  <span className="home-day__number">{dayNumber(date)}</span>
                  {entries.slice(0, 2).map((entry, index) => (
                    <span key={index} className={`home-day__tag home-day__tag--${entry.kind}`}>
                      {entry.time ? `${entry.time} ` : ''}
                      {entry.title}
                    </span>
                  ))}
                  {entries.length > 2 ? <span className="home-day__more">+{entries.length - 2} more</span> : null}
                  {entries.length === 0 ? <span className="home-day__free">Free day</span> : null}
                </button>
              </li>
            )
          })}
        </ol>
      </section>

      <section className="home-plan" aria-label={`Plan for ${longDate(selected)}`}>
        <p className="home-plan__date">
          {longDate(selected)}
          {packageItem ? ` · ${packageItem.destination}` : ''}
        </p>
        <h3>{`${dayNumber(selected)} ${new Intl.DateTimeFormat('en-GB', { month: 'short', timeZone: 'UTC' }).format(parseDay(selected))} plan`}</h3>
        <ul className="home-plan__items">
          {plan.length > 0 ? (
            plan.map((entry, index) => (
              <li key={index} className="home-plan__item">
                <span className="home-plan__icon" aria-hidden="true">
                  {ICON[entry.kind]}
                </span>
                <span>
                  <strong>
                    {entry.time ? `${entry.time}  ` : ''}
                    {entry.title}
                  </strong>
                  {entry.detail ? <small>{entry.detail}</small> : null}
                  {entry.link ? (
                    <Link className="home-plan__link" to={entry.link.to}>
                      {entry.link.label}
                    </Link>
                  ) : null}
                </span>
              </li>
            ))
          ) : (
            <li className="home-plan__item">
              <span className="home-plan__icon" aria-hidden="true">
                ✦
              </span>
              <span>
                <strong>Nothing planned</strong>
                <small>
                  {insideTrip ? 'A free day in your trip.' : trip ? 'This day is outside your trip.' : 'Nothing planned for this day.'}
                </small>
              </span>
            </li>
          )}
        </ul>
        {packageItem && insideTrip ? (
          <Link className="home-plan__package" to={`/packages/${packageItem.id}`}>
            <span>View package</span>
            <span className="home-plan__package-go" aria-hidden="true">
              →
            </span>
          </Link>
        ) : null}
      </section>
    </div>
  )
}

async function packageOf(booking: Booking): Promise<PackageResponse> {
  const packageItem = await getPackageById(booking.packageId as number)
  const { startingFlight, returnFlight } = bookingFlights(booking.snapshotDetails)
  return withStartingFlight(packageItem, startingFlight, returnFlight)
}

/**
 * Loads the traveller's holiday and its package, and what the traveller put on the calendar (paid bookings and
 * kept packages), and shows the week once everything is there.
 */
function HomeTrip() {
  const today = todayInIstanbul()
  const { user } = useAuth()
  const userId = user?.id ?? 0
  const trip = useAsync(async () => {
    const all = await listBookings()
    let rest = all
    let main: { booking: Booking; packageItem: PackageResponse } | null = null
    for (;;) {
      const booking = pickTrip(rest, today)
      if (!booking || booking.packageId == null) break
      try {
        main = { booking, packageItem: await packageOf(booking) }
        break
      } catch (error) {
        if (!(error instanceof ApiError && error.status === 404)) throw error
        rest = rest.filter((other) => other.id !== booking.id)
      }
    }
    const sources: CalendarSource[] = []
    for (const item of listCalendar(userId)) {
      if (item.startsWith('package:')) {
        const saved = getPackage(userId, item.slice('package:'.length))
        if (saved) sources.push(savedPackageSource(saved))
        continue
      }
      const booking = all.find((other) => `booking:${other.id}` === item)
      if (!booking || booking.id === main?.booking.id) continue
      if (booking.status !== 'CONFIRMED' && booking.status !== 'COMPLETED') continue
      try {
        const source = bookingSource(booking, booking.itemType === 'PACKAGE' && booking.packageId != null ? await packageOf(booking) : null)
        if (source) sources.push(source)
      } catch {
        // a package that is gone is left off the calendar
      }
    }
    return main || sources.length > 0 ? { main, sources } : null
  }, [today, userId])

  if (trip.error) return <ErrorMessage message={trip.error} onRetry={trip.reload} />
  if (trip.loading) return <Skeleton lines={5} height={22} />
  if (!trip.data) {
    return (
      <div className="home-notrip">
        <EmptyState
          title="No trip booked yet"
          description="Book a package and your week, with the flights, the hotel and the things to do, shows up here."
          action={
            <Link className="btn btn--accent" to="/packages">
              Browse packages
            </Link>
          }
        />
      </div>
    )
  }
  const { main, sources } = trip.data
  return (
    <TripWeek
      key={main?.booking.id ?? 'calendar'}
      trip={
        main
          ? { packageItem: main.packageItem, start: main.booking.serviceStartDate, end: main.booking.serviceEndDate }
          : null
      }
      sources={sources}
      today={today}
    />
  )
}

/** True when the traveller has not chosen anything yet (a new account, or preferences never filled in). */
function preferencesAreEmpty(preferences: TravelPreferences): boolean {
  return (
    preferences.budgetLevel == null &&
    preferences.travelStyle == null &&
    preferences.preferredCities.length === 0 &&
    preferences.preferredAmenities.length === 0
  )
}

/**
 * Asks a traveller with no preferences to fill them in, so the suggestions can be personal from the start. It is
 * not shown while the preferences load, when they could not be loaded, or once anything has been chosen.
 */
function PreferencesPrompt() {
  const preferences = useAsync(getPreferences, [])
  if (!preferences.data || !preferencesAreEmpty(preferences.data)) return null
  return (
    <aside className="home-prefs-bar" aria-label="Personalise your suggestions">
      <span className="home-prefs-bar__icon" aria-hidden="true">
        ★
      </span>
      <p className="home-prefs-bar__text">
        <strong>Get suggestions made for you.</strong> Tell us your budget, style and favourite places.
      </p>
      <Link className="home-prefs-bar__go" to="/profile?tab=preferences">
        Fill in preferences
      </Link>
    </aside>
  )
}

function byRating(first: PackageResponse, second: PackageResponse) {
  return (second.ourRating?.average ?? 0) - (first.ourRating?.average ?? 0)
}

/**
 * Home page of a signed-in traveller, built to the design sketch: a "Where to?" bar that leads to the search, the
 * holiday the traveller has booked laid out day by day with the plan of the chosen day, and the packages below.
 */
export function HomePage() {
  const packages = useAsync(() => searchPackages(), [])
  const [fromCountry] = useOriginCountry()
  const everything = packages.data ?? []
  const { items: all, none: noneFrom } = packagesFrom(everything, fromCountry)
  // The backend does not know the start country, so ask for as many suggestions as it gives and keep the best that
  // start there. The best rated packages stand in only when the request fails: a package missing from the answer is
  // sold out or already booked.
  const recommended = useAsync(() => getRecommendations('packages', 50), [])
  const suggestions = (recommended.data ?? [])
    .map((item) => ({ personalised: item.personalised, trip: all.find((candidate) => candidate.id === item.id) }))
    .filter((item): item is { personalised: boolean; trip: PackageResponse } => item.trip !== undefined && !isSoldOut(item.trip))
    .slice(0, 4)
  const personalised = suggestions.some((item) => item.personalised)
  const picked = recommended.error ? all.filter((item) => !isSoldOut(item)).sort(byRating).slice(0, 4) : suggestions.map((item) => item.trip)
  const pickedIds = new Set(picked.map((item) => item.id))
  const rest = all.filter((item) => !pickedIds.has(item.id)).slice(0, 4)

  return (
    <div className="home">
      <h1 className="visually-hidden">Home</h1>
      <WhereTo />
      <HomeTrip />
      <PreferencesPrompt />
      {noneFrom && !packages.loading && !packages.error ? (
        <p className="origin-note" role="status">
          No package starts in {countryName(fromCountry)} yet.{' '}
          <Link to="/profile">Change your country</Link>
        </p>
      ) : null}
      {packages.error ? <ErrorMessage message={packages.error} onRetry={packages.reload} /> : null}
      {picked.length > 0 ? (
        <>
          <PackageRow
            id="home-picked"
            title={personalised ? 'Picked for you' : 'Popular packages'}
            items={picked}
          />
          <p className="home-preferences">
            <Link to="/profile?tab=preferences">Travel preferences</Link>
          </p>
        </>
      ) : null}
      {rest.length > 0 ? (
        <PackageRow id="home-all" title="All packages" items={rest} total={all.length} totalSuffix="" />
      ) : null}
    </div>
  )
}
