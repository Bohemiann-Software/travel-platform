import { useState } from 'react'
import { Link } from 'react-router-dom'
import { listBookings } from '../api/bookings'
import { ApiError } from '../api/client'
import { getPackageById, isSoldOut, searchPackages, withStartingFlight, type PackageResponse } from '../api/packages'
import { countryName, packagesFrom, useOriginCountry } from '../lib/origin-country'
import { getPreferences, type TravelPreferences } from '../api/preferences'
import { getRecommendations } from '../api/recommendations'
import { useAsync } from '../hooks/useAsync'
import { EmptyState, ErrorMessage, Skeleton } from '../components'
import { PackageRow } from './landing/LandingPage'
import { bookingFlights } from './packages/package-booking-flights'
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
  packageItem,
  start,
  end,
  today,
}: {
  packageItem: PackageResponse
  start: string
  end: string
  today: string
}) {
  const totalDays = daysBetween(start, end) + 1
  // a holiday that is going on opens on today; one that has not started opens on its first day
  const firstShown = today > start ? today : start
  const [offset, setOffset] = useState(0)
  const [picked, setPicked] = useState<string | null>(null)

  const weekStart = addDays(firstShown, offset * WEEK)
  const days = Array.from({ length: WEEK }, (_, index) => addDays(weekStart, index))
  const selected = picked && days.includes(picked) ? picked : days.includes(today) ? today : days[0]
  const plan = entriesForDay(packageItem, start, end, selected)
  const selectedDayNumber = daysBetween(start, selected) + 1
  const insideTrip = selectedDayNumber >= 1 && selectedDayNumber <= totalDays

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
              Your trip · {packageItem.title}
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
                Back to trip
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
            const entries = entriesForDay(packageItem, start, end, date)
            const free = date < start || date > end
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
          {longDate(selected)} · {packageItem.destination}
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
                <small>{insideTrip ? 'A free day in your trip.' : 'This day is outside your trip.'}</small>
              </span>
            </li>
          )}
        </ul>
        <Link className="home-plan__package" to={`/packages/${packageItem.id}`}>
          <span>View package</span>
          <span className="home-plan__package-go" aria-hidden="true">
            →
          </span>
        </Link>
      </section>
    </div>
  )
}

/** Loads the traveller's holiday and its package, and shows the week once both are there. */
function HomeTrip() {
  const today = todayInIstanbul()
  const trip = useAsync(async () => {
    let bookings = await listBookings()
    for (;;) {
      const booking = pickTrip(bookings, today)
      if (!booking || booking.packageId == null) return null
      try {
        const packageItem = await getPackageById(booking.packageId)
        const { startingFlight, returnFlight } = bookingFlights(booking.snapshotDetails)
        return { booking, packageItem: withStartingFlight(packageItem, startingFlight, returnFlight) }
      } catch (error) {
        if (!(error instanceof ApiError && error.status === 404)) throw error
        bookings = bookings.filter((other) => other.id !== booking.id)
      }
    }
  }, [today])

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
  return (
    <TripWeek
      key={trip.data.booking.id}
      packageItem={trip.data.packageItem}
      start={trip.data.booking.serviceStartDate}
      end={trip.data.booking.serviceEndDate}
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
