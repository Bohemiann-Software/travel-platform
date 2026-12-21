import { useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  DateInput,
  EmptyState,
  ErrorMessage,
  Input,
  RatingSummary,
  Select,
  Skeleton,
  SortSelect,
} from '../../components'
import { destinationCode, destinationPhoto } from '../landing/landing-content'
import { PackagePrice } from './PackagePrice'
import { SuggestInput } from './SuggestInput'
import { cityOptions, countryOf, countryOptions, destinationMatches } from './destinations'
import {
  getPackageItinerary,
  searchPackages,
  type PackageResponse,
  type PackageStartingOption,
} from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'
import { countryName, originCountries, packagesFrom, readOriginCountry, withAvailableStartingOptions, writeOriginCountry } from '../../lib/origin-country'
import { assetUrl } from '../../lib/assets'
import { addDays, localToday } from '../../lib/dates'

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

function packageIncludes(packageItem: PackageResponse): string {
  const starting = packageItem.startingOptions?.length
    ? `Starting flights from ${[...new Set(packageItem.startingOptions.map((option) => option.flight.origin).filter(Boolean))].join(', ')}`
    : null
  const includes = getPackageItinerary(packageItem).flatMap((entry) => {
    if (entry.kind === 'flight') {
      const { flight } = entry
      const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
      const details = [
        route,
        flight.airline,
        flight.flightId ? `ID ${flight.flightId}` : '',
      ].filter(Boolean)
      return details.length > 0 ? [`Flight ${details.join(' · ')}`] : []
    }
    if (entry.kind === 'hotel') {
      return [`${entry.hotel.name?.trim() || `Hotel #${entry.hotel.hotelId}`}`]
    }
    return [
      `Day ${entry.activity.dayNumber} · ${
        entry.activity.name?.trim() || `Activity #${entry.activity.activityId}`
      }`,
    ]
  })
  return [starting, ...includes].filter(Boolean).join(' · ') || 'Package details'
}

type SortKey = 'recommended' | 'price-asc' | 'price-desc' | 'rating' | 'departure' | 'nights-asc' | 'nights-desc' | 'seats' | 'destination'

const SORT_OPTIONS: Array<{ value: SortKey; label: string }> = [
  { value: 'recommended', label: 'Recommended' },
  { value: 'price-asc', label: 'Price: low to high' },
  { value: 'price-desc', label: 'Price: high to low' },
  { value: 'rating', label: 'Best rated' },
  { value: 'departure', label: 'Earliest departure' },
  { value: 'nights-asc', label: 'Nights: fewest first' },
  { value: 'nights-desc', label: 'Nights: most first' },
  { value: 'seats', label: 'Most seats left' },
  { value: 'destination', label: 'Destination A to Z' },
]

/** The first departure that has not left yet, as a date text "2026-12-24"; null when none is set. */
function nextDeparture(packageItem: PackageResponse): string | null {
  const today = localToday()
  const dates = (packageItem.departures ?? [])
    .map((departure) => departure.departureDate)
    .filter((date) => date >= today)
    .sort()
  return dates[0] ?? null
}

function seatsLeft(packageItem: PackageResponse): number | null {
  const today = localToday()
  const open = (packageItem.departures ?? []).filter((departure) => departure.departureDate >= today)
  if (open.length === 0) return null
  return open.reduce((total, departure) => total + (departure.remainingCapacity ?? departure.capacity), 0)
}

function sortPackages(items: PackageResponse[], key: SortKey): PackageResponse[] {
  const copy = [...items]
  // a missing value goes to the end whichever way the list is sorted
  const byNumber = (value: (item: PackageResponse) => number | null, direction: 1 | -1) =>
    copy.sort((first, second) => {
      const a = value(first)
      const b = value(second)
      if (a === null && b === null) return 0
      if (a === null) return 1
      if (b === null) return -1
      return (a - b) * direction
    })
  switch (key) {
    case 'price-asc':
      return byNumber((item) => item.pricePerPerson, 1)
    case 'price-desc':
      return byNumber((item) => item.pricePerPerson, -1)
    case 'rating':
      return byNumber((item) => item.ourRating?.average ?? null, -1)
    case 'nights-asc':
      return byNumber(packageNights, 1)
    case 'nights-desc':
      return byNumber(packageNights, -1)
    case 'seats':
      return byNumber(seatsLeft, -1)
    case 'departure':
      return copy.sort((first, second) => {
        const a = nextDeparture(first)
        const b = nextDeparture(second)
        if (a === b) return 0
        if (a === null) return 1
        if (b === null) return -1
        return a < b ? -1 : 1
      })
    case 'destination':
      return copy.sort((first, second) => first.destination.localeCompare(second.destination))
    default:
      return copy
  }
}

/** What the filter rail holds; every value is text so an empty box means "no limit". */
interface PackageFilters {
  /** The country the package starts in (a two-letter code). */
  from: string
  country: string
  city: string
  maxPrice: string
  minNights: string
  maxNights: string
  departFrom: string
  departTo: string
  minRating: string
  travellers: string
}

const NO_FILTERS: PackageFilters = {
  from: '',
  country: '',
  city: '',
  maxPrice: '',
  minNights: '',
  maxNights: '',
  departFrom: '',
  departTo: '',
  minRating: '',
  travellers: '',
}

const RATING_OPTIONS = [
  { value: '3', label: '3 and up' },
  { value: '4', label: '4 and up' },
  { value: '4.5', label: '4.5 and up' },
]

function filterPackages(items: PackageResponse[], filters: PackageFilters): PackageResponse[] {
  const today = localToday()
  const number = (value: string) => (value.trim() === '' ? null : Number(value))
  const maxPrice = number(filters.maxPrice)
  const minNights = number(filters.minNights)
  const maxNights = number(filters.maxNights)
  const minRating = number(filters.minRating)
  const travellers = number(filters.travellers)

  return items.flatMap((item) => {
    if (!destinationMatches(item.destination, filters.country, filters.city)) return []
    if (!item.startingOptions?.length && maxPrice !== null && item.pricePerPerson > maxPrice) return []
    const nights = packageNights(item)
    if (minNights !== null && nights < minNights) return []
    if (maxNights !== null && nights > maxNights) return []
    if (minRating !== null && (item.ourRating?.average ?? 0) < minRating) return []
    // a departure counts when it has not left, falls in the dates asked for and has room for the party
    if (item.startingOptions?.length) {
      const matches = item.startingOptions.filter((option: PackageStartingOption) =>
        option.departureDate >= today &&
        (maxPrice === null || option.pricePerPerson <= maxPrice) &&
        (!filters.departFrom || option.departureDate >= filters.departFrom) &&
        (!filters.departTo || option.departureDate <= filters.departTo) &&
        (travellers === null || (option.remainingCapacity ?? option.capacity) >= travellers))
      return matches.length ? [withAvailableStartingOptions(item, matches)] : []
    } else if (filters.departFrom || filters.departTo || travellers !== null) {
      const fits = (item.departures ?? []).some(
        (departure) =>
          departure.departureDate >= today &&
          (!filters.departFrom || departure.departureDate >= filters.departFrom) &&
          (!filters.departTo || departure.departureDate <= filters.departTo) &&
          (travellers === null || (departure.remainingCapacity ?? departure.capacity) >= travellers),
      )
      if (!fits) return []
    }
    return [item]
  })
}

function PackageCard({ packageItem }: { packageItem: PackageResponse }) {
  const photo = packageItem.coverImageUrl ? assetUrl(packageItem.coverImageUrl) : destinationPhoto(packageItem.destination)
  const departure = nextDeparture(packageItem)
  const seats = seatsLeft(packageItem)
  const nights = packageNights(packageItem)
  const country = countryOf(packageItem.destination)
  const discount = packageItem.discountPercent && packageItem.discountPercent > 0 ? packageItem.discountPercent : null
  const rating = packageItem.ourRating?.count ? packageItem.ourRating : null
  return (
    <li className="pkg">
      <div className="pkg__media">
        {photo ? (
          <img className="pkg__photo" src={photo} alt="" />
        ) : (
          <span className="pkg__tile" aria-hidden="true">
            {destinationCode(packageItem.destination)}
          </span>
        )}
        <span className="pkg__tags">
          <span className="pkg__tag">{`${nights} nights`}</span>
          {discount ? <span className="pkg__tag pkg__tag--deal">{discount}% off</span> : null}
        </span>
      </div>
      <div className="pkg__body">
        <div className="pkg__top">
          <div>
            <h3 className="pkg__title">
              <Link to={`/packages/${packageItem.id}`}>{packageItem.title}</Link>
            </h3>
            <p className="pkg__where">{country ? `${packageItem.destination} · ${country}` : packageItem.destination}</p>
          </div>
          <PackagePrice packageItem={packageItem} />
        </div>
        <p className="pkg__includes">{packageIncludes(packageItem)}</p>
        <dl className="pkg__facts">
          <div>
            <dt>Next departure</dt>
            <dd>{departure ?? 'To be announced'}</dd>
          </div>
          <div>
            <dt>Seats left</dt>
            <dd>{seats ?? '–'}</dd>
          </div>
          {rating ? (
            <div className="pkg__rating">
              <RatingSummary average={rating.average} count={rating.count} />
            </div>
          ) : null}
          <span className="pkg__go" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2.2">
              <path d="M5 12h14M13 6l6 6-6 6" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          </span>
        </dl>
      </div>
    </li>
  )
}

export function PackageListPage() {
  const [searchParams] = useSearchParams()
  // a link such as /packages?destination=Lisbon opens the list with the box filled in
  const [filters, setFilters] = useState<PackageFilters>(() => ({
    ...NO_FILTERS,
    from: readOriginCountry(),
    city: searchParams.get('destination') ?? '',
  }))
  const changeFilter = (patch: Partial<PackageFilters>) => {
    // the start country is the same choice as on the home page
    if (patch.from !== undefined) writeOriginCountry(patch.from)
    setFilters((current) => ({ ...current, ...patch }))
  }
  const today = localToday()
  const departToMin = filters.departFrom ? addDays(filters.departFrom, 1) : today
  const changeDepartFrom = (value: string) => {
    if (value && value < today) return
    setFilters((current) => ({
      ...current,
      departFrom: value,
      departTo: current.departTo && value && current.departTo <= value ? '' : current.departTo,
    }))
  }
  const changeDepartTo = (value: string) => {
    if (value && value < departToMin) return
    setFilters((current) => ({ ...current, departTo: value }))
  }
  const [sort, setSort] = useState<SortKey>('recommended')

  // every package is loaded once and the filters work on that list, so the suggestions and the count stay in step
  const packages = useAsync(() => searchPackages(), [])

  const { items: fromOrigin, none: noneFromOrigin } = useMemo(
    () => packagesFrom(packages.data ?? [], filters.from),
    [packages.data, filters.from],
  )

  const destinations = useMemo(
    () => fromOrigin.map((item) => item.destination),
    [fromOrigin],
  )
  const countries = useMemo(
    () => countryOptions(destinations, ''),
    [destinations],
  )

  const { shown, noneFrom } = useMemo(
    () => ({
      shown: sortPackages(filterPackages(fromOrigin, filters), sort),
      noneFrom: noneFromOrigin && filterPackages(packages.data ?? [], filters).length > 0,
    }),
    [fromOrigin, noneFromOrigin, packages.data, filters, sort],
  )

  return (
    <div className="packages-page">
      <header className="packages-head">
        <div>
          <h1>Travel packages</h1>
          <p className="page-header__subtitle">Flights, stays and activities sold together. Prices are per person.</p>
        </div>
        <p className="packages-count" role="status" aria-live="polite">
          {packages.loading ? 'Loading packages…' : `${shown.length} packages`}
        </p>
      </header>

      <div className="packages-bar" role="search" aria-label="Filter the packages">
        <div className="packages-bar__cell">
          <label htmlFor="filter-from">Starting from</label>
          <Select
            id="filter-from"
            value={filters.from}
            placeholder="Any country"
            options={originCountries(packages.data ?? []).map((option) => ({ value: option.code, label: option.name }))}
            onChange={(event) => changeFilter({ from: event.target.value })}
          />
        </div>
        <div className="packages-bar__cell">
          <label htmlFor="filter-country">Country</label>
          <SuggestInput
            id="filter-country"
            value={filters.country}
            options={countryOptions(destinations, filters.country)}
            placeholder="Any country"
            onChange={(country) => changeFilter({ country })}
          />
        </div>
        <div className="packages-bar__cell">
          <label htmlFor="filter-city">City</label>
          <SuggestInput
            id="filter-city"
            value={filters.city}
            options={cityOptions(destinations, filters.country, filters.city)}
            placeholder="Any city"
            onChange={(city) =>
              // choosing a city also fills in its country
              changeFilter({ city, country: countryOf(city) ?? filters.country })
            }
          />
        </div>
        <div className="packages-bar__cell">
          <label htmlFor="filter-price">Max price (EUR)</label>
          <Input
            id="filter-price"
            type="number"
            min={0}
            inputMode="numeric"
            placeholder="No limit"
            value={filters.maxPrice}
            onChange={(event) => changeFilter({ maxPrice: event.target.value })}
          />
        </div>
        <div className="packages-bar__cell packages-bar__cell--pair">
          <span className="packages-bar__label">Departs between</span>
          <div>
            <DateInput
              aria-label="Departs from"
              placeholder="Earliest"
              min={today}
              value={filters.departFrom}
              onChange={changeDepartFrom}
            />
            <DateInput
              aria-label="Departs until"
              placeholder="Latest"
              min={departToMin}
              value={filters.departTo}
              onChange={changeDepartTo}
            />
          </div>
        </div>
        <div className="packages-bar__cell packages-bar__cell--pair">
          <span className="packages-bar__label">Nights</span>
          <div>
            <Input
              type="number"
              min={0}
              inputMode="numeric"
              placeholder="Min"
              aria-label="Fewest nights"
              value={filters.minNights}
              onChange={(event) => changeFilter({ minNights: event.target.value })}
            />
            <Input
              type="number"
              min={0}
              inputMode="numeric"
              placeholder="Max"
              aria-label="Most nights"
              value={filters.maxNights}
              onChange={(event) => changeFilter({ maxNights: event.target.value })}
            />
          </div>
        </div>
        <div className="packages-bar__cell">
          <label htmlFor="filter-travellers">Travellers</label>
          <Input
            id="filter-travellers"
            type="number"
            min={1}
            inputMode="numeric"
            placeholder="Any"
            value={filters.travellers}
            onChange={(event) => changeFilter({ travellers: event.target.value })}
          />
        </div>
        <button type="button" className="packages-bar__clear" onClick={() => {
            writeOriginCountry('')
            setFilters(NO_FILTERS)
          }}>
          Clear all
        </button>
      </div>

      <div className="packages-chips">
        <div className="packages-chips__list" role="group" aria-label="Countries">
          <button
            type="button"
            className="packages-chip"
            aria-pressed={filters.country === ''}
            onClick={() => changeFilter({ country: '', city: '' })}
          >
            All
          </button>
          {countries.map((country) => (
            <button
              key={country}
              type="button"
              className="packages-chip"
              aria-pressed={filters.country === country}
              onClick={() => changeFilter({ country, city: '' })}
            >
              {country}
            </button>
          ))}
        </div>
        <div className="packages-chips__tools">
          <label className="choice" htmlFor="filter-rating">
            <span>Our rating</span>
            <Select
              id="filter-rating"
              value={filters.minRating}
              options={RATING_OPTIONS}
              placeholder="Any"
              onChange={(event) => changeFilter({ minRating: event.target.value })}
            />
          </label>
          <SortSelect
            id="package-sort"
            value={sort}
            options={SORT_OPTIONS}
            onChange={(value) => setSort(value as SortKey)}
          />
        </div>
      </div>

      {noneFrom && !packages.loading && !packages.error ? (
        <p className="origin-note" role="status">
          No packages starting from {countryName(filters.from)} match these filters.
        </p>
      ) : null}
      {packages.error ? (
        <ErrorMessage message={packages.error} onRetry={packages.reload} />
      ) : packages.loading ? (
        <Skeleton lines={6} height={18} />
      ) : shown.length > 0 ? (
        <ul className="package-grid" aria-label="Available travel packages">
          {shown.map((packageItem) => (
            <PackageCard key={packageItem.id} packageItem={packageItem} />
          ))}
        </ul>
      ) : (
        <EmptyState
          title="No packages match this search"
          description="Try another destination, or clear the filters."
        />
      )}
    </div>
  )
}
