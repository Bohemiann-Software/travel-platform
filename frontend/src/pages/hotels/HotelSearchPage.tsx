import { useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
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
import { HotelFilters } from './HotelFilters'
import { StayRow } from './StayRow'
import { Recommendations } from '../recommendations/Recommendations'
import {
  compareHref,
  detailHref,
  isSearchable,
  nightsBetween,
  parseSearchParams,
  stayLabel,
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
  const [editingStay, setEditingStay] = useState(false)
  const [compared, setCompared] = useState<HotelSummary[]>([])

  const canSearch = isSearchable(query)
  const result = useAsync(() => searchHotels(query), [searchParams.toString()], {
    enabled: canSearch,
  })

  const apply = (patch: Partial<HotelSearchQuery>, resetPage = true) => {
    const next = { ...query, ...patch, page: resetPage ? 0 : (patch.page ?? query.page) }
    setDraft(next)
    setSearchParams(toSearchParams(next), { replace: false })
    setCompared([])
  }

  const submitStay = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    apply(draft)
    setEditingStay(false)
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
  const nights = result.data?.nights ?? nightsBetween(query.checkIn, query.checkOut)
  const currency = query.currency ?? 'EUR'
  const showStayForm = editingStay || !canSearch

  return (
    <>
      {canSearch ? (
        <div className="stay-bar">
          <h1 className="stay-bar__city">{query.city}</h1>
          <span className="stay-bar__detail">{stayLabel(query, nights)}</span>
          <span className="stay-bar__actions">
            <Button
              variant="secondary"
              size="sm"
              aria-expanded={showStayForm}
              onClick={() => setEditingStay((current) => !current)}
            >
              Change search
            </Button>
          </span>
        </div>
      ) : (
        <PageHeader title="Hotels" subtitle="Search by city and dates." />
      )}

      {showStayForm ? (
        <form className="search-bar" onSubmit={submitStay}>
          <div className="search-bar__fields">
            <FormField id="hotel-city" label="City" required>
              <Input
                id="hotel-city"
                value={draft.city}
                placeholder="Istanbul"
                onChange={(event) => setDraft({ ...draft, city: event.target.value })}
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
                onChange={(event) => setDraft({ ...draft, checkIn: event.target.value })}
                required
              />
            </FormField>
            <FormField id="hotel-checkout" label="Check-out" required>
              <DateInput
                id="hotel-checkout"
                value={draft.checkOut}
                min={draft.checkIn}
                onChange={(event) => setDraft({ ...draft, checkOut: event.target.value })}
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
      ) : null}

      {!canSearch ? (
        <div className="state-block" style={{ marginTop: 'var(--space-5)' }}>
          <p className="state-block__title">Where to next?</p>
          <p>Enter a city and a stay of at least one night to see stays.</p>
        </div>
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
            renderItem={(hotel) => (
              <StayRow
                hotel={hotel}
                detailHref={detailHref(hotel, query)}
                compared={compared.some((item) => item.externalId === hotel.externalId)}
                compareDisabled={compared.length >= MAX_COMPARED}
                onCompareChange={(next) => toggleCompare(hotel, next)}
              />
            )}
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
