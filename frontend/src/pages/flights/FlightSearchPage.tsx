import { useMemo, useState } from 'react'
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
import { AirportInput } from './AirportInput'
import { FlightFilters } from './FlightFilters'
import { FlightRow } from './FlightRow'
import { formatDuration, localDay, money, shortName } from './flight-format'
import {
  MAX_SEATS,
  compareHref,
  detailHref,
  isSearchable,
  parseSearchParams,
  toSearchParams,
  tripLabel,
} from './flight-search-params'

const MAX_COMPARED = 3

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
  const [editing, setEditing] = useState(false)
  const [compared, setCompared] = useState<FlightOffer[]>([])

  const canSearch = isSearchable(query)
  const result = useAsync(() => searchFlights(query), [searchParams.toString()], {
    enabled: canSearch,
  })

  const apply = (patch: Partial<FlightSearchQuery>, resetPage = true) => {
    const next = { ...query, ...patch, page: resetPage ? 0 : (patch.page ?? query.page) }
    setDraft(next)
    setSearchParams(toSearchParams(next), { replace: false })
    setCompared([])
  }

  const submitTrip = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!isSearchable(draft)) return
    apply(draft)
    setEditing(false)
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
  const showForm = editing || !canSearch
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
      {canSearch ? (
        <div className="stay-bar">
          <h1 className="stay-bar__city">
            {query.origin} → {query.destination}
          </h1>
          <span className="stay-bar__detail">{tripLabel(query, localDay)}</span>
          <span className="stay-bar__actions">
            <Button
              variant="secondary"
              size="sm"
              aria-expanded={showForm}
              onClick={() => setEditing((current) => !current)}
            >
              Change search
            </Button>
          </span>
        </div>
      ) : (
        <PageHeader title="Flights" subtitle="Search by airport and date." />
      )}

      {showForm ? (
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
                onChange={(event) => setDraft({ ...draft, departureDate: event.target.value })}
                required
              />
            </FormField>
            <FormField id="flight-return" label="Return (optional)">
              <DateInput
                id="flight-return"
                value={draft.returnDate ?? ''}
                min={draft.departureDate}
                onChange={(event) =>
                  setDraft({ ...draft, returnDate: event.target.value || undefined })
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
      ) : null}

      {!canSearch ? (
        <div className="state-block" style={{ marginTop: 'var(--space-5)' }}>
          <p className="state-block__title">Where to next?</p>
          <p>Enter two airports and a date to see flights.</p>
        </div>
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
