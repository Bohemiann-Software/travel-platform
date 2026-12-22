import { todayInIstanbul } from '../home/trip-week'
import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import {
  Button,
  DateInput,
  ErrorMessage,
  FormField,
  Input,
  NumberStepper,
  PageHeader,
  Pagination,
  ResultList,
  SearchLayout,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import {
  searchHotels,
  type HotelSearchQuery,
  type HotelSortOption,
  type HotelSummary,
} from '../../api/hotels'
import { RouteMap, type MapPin } from '../../components/map/RouteMap'
import { airportPlace, cityPlace, countryOfCity } from '../flights/airport-coordinates'
import { HotelFilters } from './HotelFilters'
import { StayRow } from './StayRow'
import { Recommendations } from '../recommendations/Recommendations'
import { PlanSteps } from '../trips/PlanSteps'
import { chooseHotel, readPlan } from '../plan/plan-store'
import {
  compareHref,
  detailHref,
  isSearchable,
  parseSearchParams,
  toSearchParams,
} from './hotel-search-params'

const MAX_COMPARED = 3

const SORT_TABS: { value: HotelSortOption; label: string }[] = [
  { value: 'PRICE_ASC', label: 'Cheapest' },
  { value: 'RATING_DESC', label: 'Best rated' },
  { value: 'STARS_DESC', label: 'Most stars' },
  { value: 'NAME_ASC', label: 'A to Z' },
]

/**
 * Hotel search, filtering and comparison (FR-10 to FR-12, UC-06).
 *
 * The layout follows the team design flow: the stay collapses into the yellow
 * summary bar with a "Change search" button, sorting sits above the list as
 * tabs, and the stays picked for comparison collect in a bar that follows the
 * page down to the comparison screen.
 *
 * The search itself lives in the URL, so a result page can be shared, the back
 * button works, and the detail page asks for exactly the stay the prices were
 * calculated for.
 */
export function HotelSearchPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const navigate = useNavigate()
  const query = useMemo(() => parseSearchParams(searchParams), [searchParams])
  const [draft, setDraft] = useState(query)
  useEffect(() => {
    setDraft(query)
  }, [query])
  const [compared, setCompared] = useState<HotelSummary[]>([])
  const [onMap, setOnMap] = useState<string | null>(null)
  // "flight and hotel": the flight is in the trip already and this is the second step
  const withFlight = searchParams.get('plan') === 'both'

  const canSearch = isSearchable(query)
  const result = useAsync(() => searchHotels(query), [searchParams.toString()], {
    enabled: canSearch,
  })

  const apply = (patch: Partial<HotelSearchQuery>, resetPage = true) => {
    const next = { ...query, ...patch, page: resetPage ? 0 : (patch.page ?? query.page) }
    setDraft(next)
    const params = toSearchParams(next)
    for (const key of ['plan', 'from', 'airport']) {
      const value = searchParams.get(key)
      if (value) params.set(key, value)
    }
    setSearchParams(params, { replace: false })
    setCompared([])
  }

  const choose = (hotel: HotelSummary) => {
    chooseHotel(hotel, { checkIn: query.checkIn, checkOut: query.checkOut, adults: query.adults, rooms: query.rooms })
    navigate(searchParams.get('plan') === 'own' ? '/plan' : '/summary')
  }

  const submitStay = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    apply(draft)
  }

  const clearFilters = () =>
    apply({
      minPrice: undefined,
      maxPrice: undefined,
      minRating: undefined,
      stars: [],
      amenities: [],
      boardType: undefined,
    })

  const toggleCompare = (hotel: HotelSummary, next: boolean) => {
    setCompared((current) => {
      if (!next) return current.filter((item) => item.externalId !== hotel.externalId)
      if (current.length >= MAX_COMPARED) return current
      return [...current, hotel]
    })
  }

  const hotels = result.data?.content ?? []
  const currency = query.currency ?? 'EUR'

  return (
    <>
      <PageHeader title="Hotels" subtitle="Choose the city, the dates and the stay in one place." />
      {withFlight ? (
        <>
          <PlanSteps current="hotel" />
          {readPlan().flight ? (
            <p className="plan-skip">
              Your flight is chosen. <Link to="/summary">Skip the hotel and see your trip</Link>
            </p>
          ) : null}
        </>
      ) : null}

      <form className="search-bar" onSubmit={submitStay}>
          <div className="search-bar__fields">
            <FormField id="hotel-city" label="City" required>
              <Input
                id="hotel-city"
                value={draft.city}
                placeholder="Istanbul"
                onChange={(event) => {
                  const nextCity = event.target.value
                  const inferredNext = countryOfCity(nextCity)
                  const prevInferred = countryOfCity(draft.city)
                  const shouldSyncCountry =
                    !draft.countryCode || (prevInferred !== null && draft.countryCode === prevInferred)
                  setDraft({
                    ...draft,
                    city: nextCity,
                    ...(inferredNext
                      ? { countryCode: inferredNext }
                      : shouldSyncCountry
                        ? { countryCode: '' }
                        : {}),
                  })
                }}
                required
              />
            </FormField>
            <FormField id="hotel-country" label="Country code">
              <Input
                id="hotel-country"
                value={draft.countryCode ?? ''}
                placeholder="TR"
                maxLength={2}
                onChange={(event) =>
                  setDraft({ ...draft, countryCode: event.target.value.toUpperCase() })
                }
              />
            </FormField>
            <FormField id="hotel-checkin" label="Check-in" required>
              <DateInput
                id="hotel-checkin"
                value={draft.checkIn}
                min={todayInIstanbul()}
                onChange={(value) => setDraft({ ...draft, checkIn: value })}
                required
              />
            </FormField>
            <FormField id="hotel-checkout" label="Check-out" required>
              <DateInput
                id="hotel-checkout"
                value={draft.checkOut}
                min={draft.checkIn}
                onChange={(value) => setDraft({ ...draft, checkOut: value })}
                required
              />
            </FormField>
            <NumberStepper
              label="Adults"
              value={draft.adults}
              min={1}
              max={9}
              onChange={(adults) => setDraft({ ...draft, adults })}
            />
            <NumberStepper
              label="Rooms"
              value={draft.rooms}
              min={1}
              max={5}
              onChange={(rooms) => setDraft({ ...draft, rooms })}
            />
            <Button type="submit">Search stays</Button>
          </div>
          {draft.checkOut <= draft.checkIn ? (
            <p className="field__error" role="alert">
              Check-out must be after check-in.
            </p>
          ) : null}
      </form>

      {!canSearch ? (
        <p className="hotel-map__note">Enter a city and a stay of at least one night to see stays.</p>
      ) : (
        <SearchLayout
          filters={
            <HotelFilters
              query={query}
              currency={currency}
              hotels={hotels}
              onChange={(patch) => apply(patch)}
              onClear={clearFilters}
            />
          }
        >
          {result.data?.fallbackData ? (
            <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
              <span>
                The hotel provider could not be reached, so these are saved example stays, not live
                availability.
              </span>
            </div>
          ) : null}

          <HotelResultsMap
            city={query.city}
            hotels={hotels}
            currency={currency}
            selectedId={onMap}
            airport={searchParams.get('airport')}
            onSelect={(id) => {
              setOnMap(id)
              document.getElementById(`stay-${id}`)?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
            }}
          />

          <div className="sort-tabs" role="group" aria-label="Sort stays">
            {SORT_TABS.map((tab) => (
              <button
                key={tab.value}
                type="button"
                className="sort-tabs__tab"
                aria-pressed={(query.sort ?? 'PRICE_ASC') === tab.value}
                onClick={() => apply({ sort: tab.value })}
              >
                {tab.label}
              </button>
            ))}
          </div>


          <p className="result-meta" role="status" aria-live="polite">
            <span>
              {result.loading
                ? 'Searching…'
                : `${hotels.length} of ${result.data?.totalElements ?? 0} stays`}
            </span>
            <span>Prices per night, in {currency} as the provider reports them</span>
          </p>

          <ResultList
            items={hotels}
            keyOf={(hotel) => `${hotel.source}:${hotel.externalId}`}
            loading={result.loading}
            error={result.error}
            onRetry={result.reload}
            emptyTitle="No stay matches this search"
            emptyDescription="Try different dates, a wider price range or fewer filters."
            renderItem={(hotel) => {
              const plan = searchParams.get('plan')
              const detailSuffix = `${withFlight ? '&from=flight' : ''}${plan ? `&plan=${encodeURIComponent(plan)}` : ''}`
              return (
              <StayRow
                hotel={hotel}
                detailHref={detailHref(hotel, query) + detailSuffix}
                onAddToTrip={() => choose(hotel)}
                addLabel="Choose this stay"
                compared={compared.some((item) => item.externalId === hotel.externalId)}
                compareDisabled={compared.length >= MAX_COMPARED}
                onCompareChange={(next) => toggleCompare(hotel, next)}
                selected={onMap === `${hotel.source}-${hotel.externalId}`}
                onShowOnMap={
                  typeof hotel.latitude === 'number' && typeof hotel.longitude === 'number'
                    ? () => {
                        setOnMap(`${hotel.source}-${hotel.externalId}`)
                        document.getElementById('hotel-map')?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
                      }
                    : undefined
                }
              />
              )
            }}
          />

          {compared.length > 0 ? (
            <div className="compare-bar">
              <span className="compare-bar__count">
                {compared.length} stay{compared.length === 1 ? '' : 's'} to compare
              </span>
              <span className="compare-bar__names">
                {compared.map((hotel) => hotel.name).join(' · ')}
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
                page={(query.page ?? 0) + 1}
                pageCount={result.data.totalPages}
                onChange={(page) => apply({ page: page - 1 }, false)}
              />
            </div>
          ) : null}

          {result.error ? <ErrorMessage message={result.error} onRetry={result.reload} /> : null}
        </SearchLayout>
      )}
      <Recommendations catalog="hotels" />
    </>
  )
}

/** The stays on a real map: a price pin for every hotel with a position, else the city on its own. */
function HotelResultsMap({
  city,
  hotels,
  currency,
  selectedId = null,
  onSelect,
  airport,
}: {
  city: string
  /** IATA code of the airport the traveller lands at: it is on the map in red, to see which stay is near it. */
  airport?: string | null
  hotels: HotelSummary[]
  currency: string
  selectedId?: string | null
  onSelect?: (id: string) => void
}) {
  const place = cityPlace(city) ?? { lat: 47, lon: 18, city: '' }
  const zoom = cityPlace(city) ? 11 : 4
  const pins: MapPin[] = hotels
    .filter((hotel) => typeof hotel.latitude === 'number' && typeof hotel.longitude === 'number')
    .map((hotel) => ({
      id: `${hotel.source}-${hotel.externalId}`,
      label: `${new Intl.NumberFormat('en-GB', { style: 'currency', currency, maximumFractionDigits: 0 }).format(
        hotel.offer.nightlyAmount,
      )}`,
      lat: hotel.latitude as number,
      lon: hotel.longitude as number,
      tone: 'stay' as const,
    }))
  const landing = airport ? airportPlace(airport) : null
  if (landing && airport) {
    pins.push({ id: `airport-${airport}`, label: `${airport} airport`, lat: landing.lat, lon: landing.lon, tone: 'airport' })
  }
  return (
    <div className="hotel-map" id="hotel-map">
      <RouteMap
        selectedId={selectedId}
        onSelect={onSelect}
        pins={pins}
        arc={false}
        center={{ lat: place.lat, lon: place.lon, zoom }}
        description={`Map of ${city}${pins.length ? ` with ${pins.length} stays` : ''}`}
        height={300}
      />
      {pins.length === 0 && hotels.length > 0 ? (
        <p className="hotel-map__note">
          The provider did not give hotel positions for this search, so the map shows the city only.
        </p>
      ) : null}
    </div>
  )
}
