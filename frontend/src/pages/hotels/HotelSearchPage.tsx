import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import {
  Button,
  CompareTable,
  DateInput,
  ErrorMessage,
  FormField,
  Input,
  NumberStepper,
  PageHeader,
  Pagination,
  PriceTag,
  ResultList,
  SearchLayout,
  SortSelect,
  Stars,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import {
  BOARD_TYPE_LABELS,
  HOTEL_SORT_OPTIONS,
  searchHotels,
  type HotelSearchQuery,
  type HotelSortOption,
  type HotelSummary,
} from '../../api/hotels'
import { HotelFilters } from './HotelFilters'
import { HotelResultCard } from './HotelResultCard'
import {
  detailHref,
  isSearchable,
  nightsBetween,
  parseSearchParams,
  toSearchParams,
} from './hotel-search-params'

const MAX_COMPARED = 3

/**
 * Hotel search, filtering and comparison (FR-12 to FR-14, UC-06, Figure 5).
 *
 * The search lives in the URL, so the page is shareable and the back button
 * works; every change rewrites the query string, which re-runs the request.
 */
export function HotelSearchPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const query = useMemo(() => parseSearchParams(searchParams), [searchParams])
  const [draft, setDraft] = useState(query)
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

  const nights = result.data?.nights ?? nightsBetween(query.checkIn, query.checkOut)
  const currency = query.currency ?? 'EUR'

  return (
    <>
      <PageHeader
        title={query.city ? `Hotels in ${query.city}` : 'Hotels'}
        subtitle="Search by city and dates, filter, compare prices and open a hotel for its room options."
      />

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
          <Button type="submit">Search</Button>
        </div>
        {draft.checkOut <= draft.checkIn ? (
          <p className="field__error" role="alert">
            Check-out must be after check-in.
          </p>
        ) : null}
      </form>

      {!canSearch ? (
        <div className="state-block" style={{ marginTop: 'var(--space-5)' }}>
          <p className="state-block__title">Where are you going?</p>
          <p>Enter a city and a stay of at least one night to see hotels.</p>
        </div>
      ) : (
        <div style={{ marginTop: 'var(--space-5)' }}>
          <SearchLayout
            filters={
              <HotelFilters
                query={query}
                currency={currency}
                onChange={(patch) => apply(patch)}
                onClear={clearFilters}
              />
            }
          >
            {result.data?.fallbackData ? (
              <div className="error-message" role="status" style={{ marginBottom: 'var(--space-4)' }}>
                <span>
                  The hotel provider could not be reached, so these are saved example offers, not live
                  availability.
                </span>
              </div>
            ) : null}

            <ResultList
              items={result.data?.content ?? []}
              keyOf={(hotel) => `${hotel.source}:${hotel.externalId}`}
              loading={result.loading}
              error={result.error}
              onRetry={result.reload}
              emptyTitle="No hotels match this search"
              emptyDescription="Try different dates, a wider price range or fewer amenities."
              toolbar={
                <>
                  <span>
                    {result.loading
                      ? 'Searching…'
                      : `${result.data?.totalElements ?? 0} hotels · ${nights} night${
                          nights === 1 ? '' : 's'
                        } · prices in ${currency}`}
                  </span>
                  <SortSelect
                    id="hotel-sort"
                    value={query.sort ?? 'PRICE_ASC'}
                    options={HOTEL_SORT_OPTIONS.map((option) => ({ ...option }))}
                    onChange={(value) => apply({ sort: value as HotelSortOption })}
                  />
                </>
              }
              renderItem={(hotel) => (
                <HotelResultCard
                  hotel={hotel}
                  detailHref={detailHref(hotel, query)}
                  compared={compared.some((item) => item.externalId === hotel.externalId)}
                  compareDisabled={compared.length >= MAX_COMPARED}
                  onCompareChange={(next) => toggleCompare(hotel, next)}
                />
              )}
            />

            {compared.length > 1 ? (
              <section style={{ marginTop: 'var(--space-5)' }}>
                <h2>Compare prices</h2>
                <CompareTable
                  items={compared}
                  fields={[
                    { label: 'Hotel', render: (hotel) => hotel.name },
                    {
                      label: 'Stars',
                      render: (hotel) =>
                        hotel.stars ? <Stars value={hotel.stars} /> : 'not stated',
                    },
                    {
                      label: 'Price per night',
                      render: (hotel) => (
                        <PriceTag
                          amount={hotel.offer.nightlyAmount}
                          currency={hotel.offer.currency}
                        />
                      ),
                    },
                    {
                      label: `Total for ${nights} night${nights === 1 ? '' : 's'}`,
                      render: (hotel) => (
                        <PriceTag amount={hotel.offer.totalAmount} currency={hotel.offer.currency} />
                      ),
                    },
                    {
                      label: 'Room and board',
                      render: (hotel) =>
                        `${hotel.offer.roomName} · ${BOARD_TYPE_LABELS[hotel.offer.boardType]}`,
                    },
                    {
                      label: 'Free cancellation',
                      render: (hotel) => (hotel.offer.refundable ? 'yes' : 'no'),
                    },
                    {
                      label: 'Our rating',
                      render: (hotel) =>
                        hotel.ourRating?.average === null || hotel.ourRating?.average === undefined
                          ? 'no reviews yet'
                          : `${hotel.ourRating.average.toFixed(1)} / 5 (${hotel.ourRating.count})`,
                    },
                    {
                      label: 'Provider score',
                      render: (hotel) =>
                        hotel.providerRating ? hotel.providerRating.toFixed(1) : 'not stated',
                    },
                  ]}
                />
                <Button variant="ghost" size="sm" onClick={() => setCompared([])}>
                  Clear comparison
                </Button>
              </section>
            ) : compared.length === 1 ? (
              <p className="field__hint" style={{ marginTop: 'var(--space-3)' }}>
                Pick one more hotel to compare them side by side (up to {MAX_COMPARED}).
              </p>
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
        </div>
      )}
    </>
  )
}
