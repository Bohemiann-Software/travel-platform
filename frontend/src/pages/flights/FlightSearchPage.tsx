import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import {
  Button,
  DateInput,
  ErrorMessage,
  FormField,
  NumberStepper,
  PageHeader,
  Pagination,
  ResultList,
  SearchLayout,
  Select,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import {
  CABIN_LABELS,
  searchFlights,
  type CabinClass,
  type FlightOffer,
  type FlightSearchQuery,
  type FlightSortOption,
} from '../../api/flights'
import { RouteMap } from '../../components/map/RouteMap'
import { distanceKm } from '../../lib/geo'
import { hotelStayAfter } from '../trips/save-to-trip'
import { chooseFlight, readPlan } from '../plan/plan-store'
import { PlanSteps } from '../trips/PlanSteps'
import { airportPlace } from './airport-coordinates'
import { AirportInput } from './AirportInput'
import { FlightFilters } from './FlightFilters'
import { FlightRow } from './FlightRow'
import { formatDuration, money, shortName } from './flight-format'
import {
  MAX_SEATS,
  compareHref,
  detailHref,
  isoDate,
  isSearchable,
  parseSearchParams,
  toSearchParams,
} from './flight-search-params'

const MAX_COMPARED = 3

const COMPARED_KEY = 'travel-platform.compared-flights'

/** The flights picked for comparison in this very search; another search starts with none. */
function readCompared(searchKey: string): FlightOffer[] {
  try {
    const raw = window.sessionStorage.getItem(COMPARED_KEY)
    const saved = raw ? (JSON.parse(raw) as { key: string; offers: FlightOffer[] }) : null
    return saved && saved.key === searchKey && Array.isArray(saved.offers) ? saved.offers : []
  } catch {
    return []
  }
}

function writeCompared(searchKey: string, offers: FlightOffer[]): void {
  try {
    window.sessionStorage.setItem(COMPARED_KEY, JSON.stringify({ key: searchKey, offers }))
  } catch {
    // no storage: the picks are lost when the page is left
  }
}

const CABIN_OPTIONS = (Object.keys(CABIN_LABELS) as CabinClass[]).map((value) => ({
  value,
  label: CABIN_LABELS[value],
}))

function formatSavedAt(fetchedAt: string | null): string | null {
  if (!fetchedAt) return null
  const date = new Date(fetchedAt)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
}

/**
 * Flight search, filtering and comparison (FR-07 to FR-09, design screen 03).
 *
 * Same shape as the hotel search: the trip collapses into the yellow route
 * band with a "Change search" button, sorting sits above the list as tabs
 * (cheapest / fastest / best value show the price and duration the backend
 * highlights), and the offers picked for comparison collect in a bar that
 * follows the page. The search lives in the URL.
 *
 * When the provider is unavailable the backend answers with saved example
 * fares and `fallbackData: true`; the banner says so, because those are not
 * live prices.
 */
export function FlightSearchPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const navigate = useNavigate()
  const query = useMemo(() => parseSearchParams(searchParams), [searchParams])
  const [draft, setDraft] = useState(query)
  // the flights picked for comparison wait in the browser, so "Back to flight results" finds them still picked
  const searchKey = searchParams.toString()
  const [compared, setCompared] = useState<FlightOffer[]>(() => readCompared(searchKey))
  useEffect(() => writeCompared(searchKey, compared), [searchKey, compared])
  // "flight and hotel": the flight is followed by the choice of a stay
  const withHotel = searchParams.get('plan') === 'both'

  const canSearch = isSearchable(query)
  const result = useAsync(() => searchFlights(query), [searchParams.toString()], {
    enabled: canSearch,
  })

  const apply = (patch: Partial<FlightSearchQuery>, resetPage = true) => {
    const next = { ...query, ...patch, page: resetPage ? 0 : (patch.page ?? query.page) }
    setDraft(next)
    const params = toSearchParams(next)
    for (const key of ['plan']) {
      const value = searchParams.get(key)
      if (value) params.set(key, value)
    }
    setSearchParams(params, { replace: false })
    setCompared([])
  }

  const submitTrip = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!isSearchable(draft)) return
    apply(draft)
  }

  const clearFilters = () =>
    apply({
      maxStops: undefined,
      airlines: [],
      minPrice: undefined,
      maxPrice: undefined,
      departureTimes: [],
      checkedBagIncluded: undefined,
    })

  const choose = (offer: FlightOffer) => {
    chooseFlight(offer, (query.adults ?? 1) + (query.children ?? 0))
    if (searchParams.get('plan') === 'own') {
      navigate('/plan')
      return
    }
    // "flight and hotel": a stay is still to be chosen; every other way ends at the summary
    if (withHotel && !readPlan().hotel) {
      const stay = hotelStayAfter(offer)
      const params = new URLSearchParams({
        city: stay.city,
        checkIn: stay.checkIn,
        checkOut: stay.checkOut,
        adults: String(query.adults ?? 1),
        plan: 'both',
        from: 'flight',
      })
      if (stay.countryCode) params.set('countryCode', stay.countryCode)
      navigate(`/hotels?${params.toString()}`)
      return
    }
    navigate('/summary')
  }

  const toggleCompare = (offer: FlightOffer, next: boolean) => {
    setCompared((current) => {
      if (!next) return current.filter((item) => item.offerId !== offer.offerId)
      if (current.length >= MAX_COMPARED) return current
      return [...current, offer]
    })
  }

  const offers = result.data?.content ?? []
  const currency = result.data?.currency ?? 'EUR'
  const highlights = result.data?.highlights ?? null
  const today = isoDate(0)
  const savedAt = formatSavedAt(result.data?.fetchedAt ?? null)

  const sortTabs: { value: FlightSortOption; label: string; detail: string | null }[] = [
    {
      value: 'PRICE_ASC',
      label: 'Cheapest',
      detail: highlights?.cheapest
        ? `${money(highlights.cheapest.pricePerPassenger, currency)} · ${formatDuration(highlights.cheapest.durationMinutes)}`
        : null,
    },
    {
      value: 'DURATION_ASC',
      label: 'Fastest',
      detail: highlights?.fastest
        ? `${money(highlights.fastest.pricePerPassenger, currency)} · ${formatDuration(highlights.fastest.durationMinutes)}`
        : null,
    },
    {
      value: 'BEST_VALUE',
      label: 'Best value',
      detail: highlights?.bestValue
        ? `${money(highlights.bestValue.pricePerPassenger, currency)} · ${formatDuration(highlights.bestValue.durationMinutes)}`
        : null,
    },
    { value: 'DEPARTURE_ASC', label: 'Earliest departure', detail: null },
  ]

  const draftSeatsOk = draft.adults + draft.children <= MAX_SEATS
  const draftInfantsOk = draft.infants <= draft.adults
  const draftSameAirport = draft.origin !== '' && draft.origin === draft.destination
  const draftReturnOk = !draft.returnDate || draft.returnDate >= draft.departureDate

  return (
    <>
      <PageHeader title="Flights" subtitle="Choose the route, the day and the flight in one place." />
      {withHotel ? <PlanSteps current="flight" /> : null}

      <form className="search-bar" onSubmit={submitTrip}>
          <div className="search-bar__fields">
            <FormField id="flight-origin" label="From" required>
              <AirportInput
                id="flight-origin"
                value={draft.origin}
                placeholder="IST"
                onChange={(origin) => setDraft({ ...draft, origin })}
              />
            </FormField>
            <FormField id="flight-destination" label="To" required>
              <AirportInput
                id="flight-destination"
                value={draft.destination}
                placeholder="LHR"
                onChange={(destination) => setDraft({ ...draft, destination })}
              />
            </FormField>
            <FormField id="flight-departure" label="Departure" required>
              <DateInput
                id="flight-departure"
                value={draft.departureDate}
                min={today}
                onChange={(value) => setDraft({ ...draft, departureDate: value })}
                required
              />
            </FormField>
            <FormField id="flight-return" label="Return (optional)">
              <DateInput
                id="flight-return"
                value={draft.returnDate ?? ''}
                min={draft.departureDate}
                onChange={(value) =>
                  setDraft({ ...draft, returnDate: value || undefined })
                }
              />
            </FormField>
            <NumberStepper
              label="Adults"
              value={draft.adults}
              min={1}
              max={MAX_SEATS}
              onChange={(adults) => setDraft({ ...draft, adults })}
            />
            <NumberStepper
              label="Children"
              value={draft.children}
              min={0}
              max={MAX_SEATS - 1}
              onChange={(children) => setDraft({ ...draft, children })}
            />
            <NumberStepper
              label="Infants"
              value={draft.infants}
              min={0}
              max={MAX_SEATS}
              onChange={(infants) => setDraft({ ...draft, infants })}
            />
            <FormField id="flight-cabin" label="Cabin">
              <Select
                id="flight-cabin"
                options={CABIN_OPTIONS}
                value={draft.cabinClass}
                onChange={(event) =>
                  setDraft({ ...draft, cabinClass: event.target.value as CabinClass })
                }
              />
            </FormField>
            <Button type="submit">Search flights</Button>
          </div>
          {draftSameAirport ? (
            <p className="field__error" role="alert">
              Choose two different airports.
            </p>
          ) : null}
          {!draftReturnOk ? (
            <p className="field__error" role="alert">
              The return date must not be before the departure date.
            </p>
          ) : null}
          {!draftSeatsOk ? (
            <p className="field__error" role="alert">
              Adults and children together can book at most {MAX_SEATS} seats.
            </p>
          ) : null}
          {!draftInfantsOk ? (
            <p className="field__error" role="alert">
              Each infant travels on an adult&apos;s lap, so infants cannot outnumber adults.
            </p>
          ) : null}
      </form>

      {!canSearch ? (
        <FlightStart
          onPick={(origin, destination) => apply({ origin, destination })}
        />
      ) : (
        <SearchLayout
          filters={
            <FlightFilters
              query={query}
              facets={result.data?.facets ?? null}
              currency={currency}
              onChange={(patch) => apply(patch)}
              onClear={clearFilters}
            />
          }
        >
          {result.data?.fallbackData ? (
            <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
              <span>
                Live prices are unavailable right now. These are saved example fares
                {savedAt ? ` from ${savedAt}` : ''}, not live availability.
              </span>
              <Button variant="secondary" size="sm" onClick={result.reload}>
                Try live prices again
              </Button>
            </div>
          ) : null}

          <FlightDayStrip
            departure={query.departureDate}
            today={today}
            onPick={(departureDate) =>
              apply({
                departureDate,
                returnDate:
                  query.returnDate && query.returnDate < departureDate ? undefined : query.returnDate,
              })
            }
          />

          <FlightRouteMap origin={query.origin} destination={query.destination} />


          <div className="sort-tabs" role="group" aria-label="Sort flights">
            {sortTabs.map((tab) => (
              <button
                key={tab.value}
                type="button"
                className="sort-tabs__tab"
                aria-pressed={query.sort === tab.value}
                onClick={() => apply({ sort: tab.value })}
              >
                {tab.label}
                {tab.detail ? <span className="sort-tabs__detail"> {tab.detail}</span> : null}
              </button>
            ))}
          </div>

          <p className="result-meta" role="status" aria-live="polite">
            <span>
              {result.loading
                ? 'Searching…'
                : `${offers.length} of ${result.data?.totalElements ?? 0} flights`}
            </span>
            <span>
              Prices per passenger, taxes included, in {currency} as the provider reports them
            </span>
          </p>

          <ResultList
            items={offers}
            keyOf={(offer) => offer.offerId}
            loading={result.loading}
            error={result.error}
            onRetry={result.reload}
            emptyTitle="No flight matches this search"
            emptyDescription="Try other dates, allow more stops or clear some filters."
            renderItem={(offer) => (
              <FlightRow
                offer={offer}
                detailHref={detailHref(offer, query)}
                compared={compared.some((item) => item.offerId === offer.offerId)}
                compareDisabled={compared.length >= MAX_COMPARED}
                onCompareChange={(next) => toggleCompare(offer, next)}
                onAddToTrip={() => choose(offer)}
                addLabel={withHotel && !readPlan().hotel ? 'Choose and pick a hotel' : 'Choose this flight'}
              />
            )}
          />

          {compared.length > 0 ? (
            <div className="compare-bar">
              <span className="compare-bar__count">
                {compared.length} flight{compared.length === 1 ? '' : 's'} to compare
              </span>
              <span className="compare-bar__names">
                {compared.map(shortName).join(' · ')}
              </span>
              <span className="compare-bar__actions">
                <Button variant="on-primary" size="sm" onClick={() => setCompared([])}>
                  Clear
                </Button>
                <Button
                  variant="accent"
                  size="sm"
                  disabled={compared.length < 2}
                  onClick={() => navigate(compareHref(compared, query))}
                >
                  Compare side by side
                </Button>
              </span>
            </div>
          ) : null}

          {result.data && result.data.totalPages > 1 ? (
            <div style={{ marginTop: 'var(--space-5)' }}>
              <Pagination
                page={query.page + 1}
                pageCount={result.data.totalPages}
                onChange={(page) => apply({ page: page - 1 }, false)}
              />
            </div>
          ) : null}

          {result.error ? <ErrorMessage message={result.error} onRetry={result.reload} /> : null}
        </SearchLayout>
      )}
    </>
  )
}

/** The route of the search on a real map: both airports and the arc between them. */
function FlightRouteMap({ origin, destination }: { origin: string; destination: string }) {
  const from = airportPlace(origin)
  const to = airportPlace(destination)
  if (!from || !to) return null
  const km = Math.round(distanceKm(from, to))
  return (
    <div className="flight-map">
      <RouteMap
        description={`Map of the route from ${origin} to ${destination}, about ${km.toLocaleString('en-GB')} kilometres`}
        pins={[
          { id: origin, label: `${origin.toUpperCase()} · ${from.city}`, lat: from.lat, lon: from.lon, tone: 'from' },
          { id: destination, label: `${destination.toUpperCase()} · ${to.city}`, lat: to.lat, lon: to.lon, tone: 'to' },
        ]}
        height={300}
      />
      <p className="flight-map__card">
        <strong>
          {origin.toUpperCase()} → {destination.toUpperCase()}
        </strong>
        <span>{km.toLocaleString('en-GB')} km</span>
      </p>
    </div>
  )
}

const DAY_MS = 86_400_000

function shiftIso(iso: string, days: number): string {
  return new Date(Date.parse(`${iso}T00:00:00Z`) + days * DAY_MS).toISOString().slice(0, 10)
}

/** Seven days around the chosen one, never before today; the month and year are written out. */
function FlightDayStrip({
  departure,
  today,
  onPick,
}: {
  departure: string
  today: string
  onPick: (iso: string) => void
}) {
  const first = shiftIso(departure, -3) < today ? today : shiftIso(departure, -3)
  const days = Array.from({ length: 7 }, (_, index) => shiftIso(first, index))
  const month = new Date(`${departure}T00:00:00Z`).toLocaleDateString('en-GB', {
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  })
  return (
    <div className="flight-day-strip" role="group" aria-label="Departure day">
      <span className="flight-day-strip__month">{month}</span>
      {days.map((iso) => {
        const date = new Date(`${iso}T00:00:00Z`)
        const weekday = date.toLocaleDateString('en-GB', { weekday: 'short', timeZone: 'UTC' })
        return (
          <button
            key={iso}
            type="button"
            className="flight-day"
            aria-pressed={iso === departure}
            aria-label={date.toLocaleDateString('en-GB', {
              weekday: 'long',
              day: 'numeric',
              month: 'long',
              year: 'numeric',
              timeZone: 'UTC',
            })}
            onClick={() => onPick(iso)}
          >
            <small>{weekday}</small>
            <strong>{date.getUTCDate()}</strong>
          </button>
        )
      })}
    </div>
  )
}

const POPULAR_ROUTES: [string, string][] = [
  ['IST', 'LHR'],
  ['IST', 'CDG'],
  ['IST', 'AMS'],
  ['IST', 'BCN'],
  ['IST', 'FCO'],
  ['SAW', 'AYT'],
  ['IST', 'DXB'],
  ['IST', 'JFK'],
]

/** Before the first search: a map of where flights go and routes to start from, not an empty box. */
function FlightStart({ onPick }: { onPick: (origin: string, destination: string) => void }) {
  return (
    <section className="flight-start" aria-labelledby="flight-start-title">
      <div className="flight-start__map">
        <RouteMap
          pins={[]}
          arc={false}
          center={{ lat: 46, lon: 20, zoom: 4 }}
          description="Map of Europe and the Middle East, ready for a route"
          height={340}
        />
      </div>
      <div className="flight-start__panel">
        <h2 id="flight-start-title" className="flight-start__title">
          Where to next?
        </h2>
        <p>Type two airports above, or start from a popular route.</p>
        <ul className="flight-start__routes">
          {POPULAR_ROUTES.map(([from, to]) => (
            <li key={`${from}${to}`}>
              <button type="button" onClick={() => onPick(from, to)}>
                <strong>
                  {from} <ArrowIcon /> {to}
                </strong>
                <small>
                  {airportPlace(from)?.city} to {airportPlace(to)?.city}
                </small>
              </button>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

function ArrowIcon() {
  return (
    <svg width="18" height="12" viewBox="0 0 18 12" aria-hidden="true" focusable="false">
      <path d="M1 6h15M11 1l5 5-5 5" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}
