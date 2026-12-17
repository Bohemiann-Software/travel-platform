import { useMemo } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  Button,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  PageHeader,
  PriceTag,
  RatingSummary,
  Skeleton,
  Table,
} from '../../components'
import type { TableColumn } from '../../components'
import { getPackageFlights, searchPackages, type PackageResponse } from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'

function packageNights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

function packageIncludes(packageItem: PackageResponse): string {
  const includes: string[] = []
  const flights = getPackageFlights(packageItem)
  for (const flight of flights) {
    const route = [flight.origin, flight.destination].filter(Boolean).join(' → ')
    const details = [
      route,
      flight.airline,
      flight.flightId ? `ID ${flight.flightId}` : '',
    ].filter(Boolean)
    if (details.length > 0) includes.push(`Flight ${details.join(' · ')}`)
  }
  const hotelCount = packageItem.hotels?.length ?? 0
  const activityCount = packageItem.activities?.length ?? 0
  if (hotelCount > 0) includes.push(`${hotelCount} ${hotelCount === 1 ? 'hotel' : 'hotels'}`)
  if (activityCount > 0) {
    includes.push(`${activityCount} ${activityCount === 1 ? 'activity' : 'activities'}`)
  }
  return includes.length > 0 ? includes.join(' · ') : 'Package details'
}

export function PackageListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const searchKey = searchParams.toString()
  const destination = searchParams.get('destination') ?? ''
  const keyword = searchParams.get('keyword') ?? ''

  const packages = useAsync(
    () =>
      searchPackages({
        destination: destination || undefined,
        keyword: keyword || undefined,
      }),
    [searchKey],
  )

  const columns = useMemo<TableColumn<PackageResponse>[]>(
    () => [
      {
        key: 'package',
        header: 'Package',
        render: (packageItem) => (
          <>
            <Link to={`/packages/${packageItem.id}`}>{packageItem.title}</Link>
            <span className="stay-row__per">{packageItem.destination}</span>
          </>
        ),
      },
      {
        key: 'includes',
        header: 'Includes',
        render: packageIncludes,
      },
      {
        key: 'nights',
        header: 'Nights',
        render: (packageItem) => `${packageNights(packageItem)} nights`,
      },
      {
        key: 'rating',
        header: 'Rating',
        render: (packageItem) => (
          <RatingSummary
            average={packageItem.ourRating?.average ?? null}
            count={packageItem.ourRating?.count}
          />
        ),
      },
      {
        key: 'price',
        header: 'From',
        render: (packageItem) => (
          <PriceTag
            amount={packageItem.pricePerPerson}
            currency={packageItem.currency}
            unit="per person"
          />
        ),
      },
      {
        key: 'view',
        header: '',
        render: (packageItem) => (
          <Link to={`/packages/${packageItem.id}`} aria-label={`View ${packageItem.title}`}>
            View
          </Link>
        ),
      },
    ],
    [],
  )

  const submitSearch = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const formData = new FormData(event.currentTarget)
    const nextDestination = String(formData.get('destination') ?? '').trim()
    const nextKeyword = String(formData.get('keyword') ?? '').trim()
    const nextParams = new URLSearchParams()
    if (nextDestination) nextParams.set('destination', nextDestination)
    if (nextKeyword) nextParams.set('keyword', nextKeyword)
    setSearchParams(nextParams)
  }

  return (
    <>
      <PageHeader
        title="Travel packages"
        subtitle="Flights, stays and activities sold together. Prices are per person."
      />

      <form key={searchKey} className="search-bar" onSubmit={submitSearch}>
        <div className="search-bar__fields">
          <FormField id="package-destination" label="Destination">
            <Input
              id="package-destination"
              name="destination"
              defaultValue={destination}
              placeholder="Anywhere"
            />
          </FormField>
          <FormField id="package-keyword" label="Search packages">
            <Input
              id="package-keyword"
              name="keyword"
              defaultValue={keyword}
              placeholder="Package name or destination"
            />
          </FormField>
          <Button type="submit">Show packages</Button>
        </div>
      </form>

      <p className="result-meta" role="status" aria-live="polite">
        {packages.loading
          ? 'Loading packages…'
          : `${packages.data?.length ?? 0} packages`}
      </p>

      {packages.error ? (
        <ErrorMessage message={packages.error} onRetry={packages.reload} />
      ) : packages.loading ? (
        <Skeleton lines={6} height={18} />
      ) : packages.data && packages.data.length > 0 ? (
        <Table
          columns={columns}
          rows={packages.data}
          keyOf={(packageItem) => packageItem.id}
          caption="Available travel packages"
        />
      ) : (
        <EmptyState
          title="No packages match this search"
          description="Try another destination or search term."
        />
      )}
    </>
  )
}
