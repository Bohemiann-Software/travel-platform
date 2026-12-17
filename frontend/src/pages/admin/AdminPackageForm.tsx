import { useState } from 'react'
import {
  Button,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  PageHeader,
  Skeleton,
  Textarea,
  useToast,
} from '../../components'
import {
  createPackage,
  getPackageById,
  getPackageFlights,
  updatePackage,
} from '../../api/packages'
import type {
  PackageActivity,
  PackageDeparture,
  PackageFlight,
  PackageHotel,
  PackageRequest,
  PackageResponse,
} from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'

interface AdminPackageFormProps {
  packageId: number | null
  onCancel: () => void
  onSaved: () => void
}

interface HotelDraft {
  hotelId: string
  nights: string
}

interface ActivityDraft {
  activityId: string
  dayNumber: string
}

interface FlightDraft {
  flightId: string
  origin: string
  destination: string
  airline: string
}

interface DepartureDraft {
  departureDate: string
  capacity: string
}

interface PackageDraft {
  title: string
  destination: string
  description: string
  durationDays: string
  pricePerPerson: string
  currency: string
  flights: FlightDraft[]
  departures: DepartureDraft[]
  hotels: HotelDraft[]
  activities: ActivityDraft[]
}

function packageToDraft(packageItem: PackageResponse | null): PackageDraft {
  return {
    title: packageItem?.title ?? '',
    destination: packageItem?.destination ?? '',
    description: packageItem?.description ?? '',
    durationDays: packageItem?.durationDays.toString() ?? '',
    pricePerPerson: packageItem?.pricePerPerson.toString() ?? '',
    currency: packageItem?.currency ?? 'EUR',
    flights: packageItem
      ? getPackageFlights(packageItem).map((flight) => ({
          flightId: flight.flightId?.toString() ?? '',
          origin: flight.origin ?? '',
          destination: flight.destination ?? '',
          airline: flight.airline ?? '',
        }))
      : [],
    departures: (packageItem?.departures ?? []).map((departure) => ({
      departureDate: departure.departureDate,
      capacity: departure.capacity.toString(),
    })),
    hotels: (packageItem?.hotels ?? []).map((hotel) => ({
      hotelId: hotel.hotelId.toString(),
      nights: hotel.nights.toString(),
    })),
    activities: (packageItem?.activities ?? []).map((activity) => ({
      activityId: activity.activityId.toString(),
      dayNumber: activity.dayNumber.toString(),
    })),
  }
}

function optionalText(value: string): string | null {
  return value.trim() || null
}

function localToday(): string {
  const today = new Date()
  today.setMinutes(today.getMinutes() - today.getTimezoneOffset())
  return today.toISOString().slice(0, 10)
}

function localTomorrow(): string {
  const tomorrow = new Date()
  tomorrow.setDate(tomorrow.getDate() + 1)
  tomorrow.setMinutes(tomorrow.getMinutes() - tomorrow.getTimezoneOffset())
  return tomorrow.toISOString().slice(0, 10)
}

function buildPackageRequest(draft: PackageDraft): PackageRequest {
  const flights: PackageFlight[] = draft.flights
    .filter(
      (flight) =>
        flight.flightId.trim() ||
        flight.origin.trim() ||
        flight.destination.trim() ||
        flight.airline.trim(),
    )
    .map((flight) => ({
      flightId: flight.flightId.trim() ? Number(flight.flightId) : null,
      origin: optionalText(flight.origin),
      destination: optionalText(flight.destination),
      airline: optionalText(flight.airline),
    }))
  const departures: PackageDeparture[] = draft.departures.map((departure) => ({
    departureDate: departure.departureDate,
    capacity: Number(departure.capacity),
  }))
  const hotels: PackageHotel[] = draft.hotels.map((hotel) => ({
    hotelId: Number(hotel.hotelId),
    nights: Number(hotel.nights),
  }))
  const activities: PackageActivity[] = draft.activities.map((activity) => ({
    activityId: Number(activity.activityId),
    dayNumber: Number(activity.dayNumber),
  }))

  return {
    title: draft.title.trim(),
    destination: draft.destination.trim(),
    description: optionalText(draft.description),
    durationDays: Number(draft.durationDays),
    pricePerPerson: Number(draft.pricePerPerson),
    currency: draft.currency,
    flightOrigin: flights[0]?.origin ?? null,
    flightDestination: flights[0]?.destination ?? null,
    airline: flights[0]?.airline ?? null,
    flights,
    departures,
    hotels,
    activities,
  }
}

export function AdminPackageForm({ packageId, onCancel, onSaved }: AdminPackageFormProps) {
  const packageDetails = useAsync(
    () => (packageId === null ? Promise.resolve(null) : getPackageById(packageId)),
    [packageId],
    { enabled: packageId !== null },
  )

  if (packageId !== null && packageDetails.loading) {
    return (
      <>
        <PageHeader title="Edit package" subtitle="Loading package details…" />
        <Skeleton lines={7} height={18} />
      </>
    )
  }

  if (packageId !== null && packageDetails.error) {
    return (
      <>
        <PageHeader
          title="Edit package"
          actions={
            <Button variant="secondary" onClick={onCancel}>
              Back to packages
            </Button>
          }
        />
        <ErrorMessage message={packageDetails.error} onRetry={packageDetails.reload} />
      </>
    )
  }

  if (packageId !== null && !packageDetails.data) {
    return (
      <>
        <PageHeader title="Edit package" />
        <EmptyState
          title="This package could not be found"
          action={
            <Button variant="secondary" onClick={onCancel}>
              Back to packages
            </Button>
          }
        />
      </>
    )
  }

  return (
    <PackageEditor
      key={packageId ?? 'new'}
      packageId={packageId}
      initialPackage={packageDetails.data}
      onCancel={onCancel}
      onSaved={onSaved}
    />
  )
}

function PackageEditor({
  packageId,
  initialPackage,
  onCancel,
  onSaved,
}: {
  packageId: number | null
  initialPackage: PackageResponse | null
  onCancel: () => void
  onSaved: () => void
}) {
  const [draft, setDraft] = useState(() => packageToDraft(initialPackage))
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const { showToast } = useToast()
  const isEditing = packageId !== null

  const setField = (
    field: keyof Omit<PackageDraft, 'departures' | 'flights' | 'hotels' | 'activities'>,
    value: string,
  ) => {
    setDraft((current) => ({ ...current, [field]: value }))
  }

  const setFlightField = (index: number, field: keyof FlightDraft, value: string) => {
    setDraft((current) => ({
      ...current,
      flights: current.flights.map((flight, row) =>
        row === index ? { ...flight, [field]: value } : flight,
      ),
    }))
  }

  const setHotelField = (index: number, field: keyof HotelDraft, value: string) => {
    setDraft((current) => ({
      ...current,
      hotels: current.hotels.map((hotel, row) =>
        row === index ? { ...hotel, [field]: value } : hotel,
      ),
    }))
  }

  const setActivityField = (index: number, field: keyof ActivityDraft, value: string) => {
    setDraft((current) => ({
      ...current,
      activities: current.activities.map((activity, row) =>
        row === index ? { ...activity, [field]: value } : activity,
      ),
    }))
  }

  const setDepartureField = (
    index: number,
    field: keyof DepartureDraft,
    value: string,
  ) => {
    setDraft((current) => ({
      ...current,
      departures: current.departures.map((departure, row) =>
        row === index ? { ...departure, [field]: value } : departure,
      ),
    }))
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError(null)
    const durationDays = Number(draft.durationDays)
    if (draft.activities.some((activity) => Number(activity.dayNumber) > durationDays)) {
      setFormError('Activity day must be within the package duration.')
      return
    }
    if (
      draft.flights.some(
        (flight) =>
          flight.flightId.trim() &&
          (!Number.isSafeInteger(Number(flight.flightId)) || Number(flight.flightId) < 1),
      )
    ) {
      setFormError('Flight IDs must be positive whole numbers.')
      return
    }
    if (draft.departures.length === 0) {
      setFormError('Add at least one departure date and capacity.')
      return
    }
    if (draft.departures.some((departure) => departure.departureDate <= localToday())) {
      setFormError('Departure dates must be in the future.')
      return
    }
    if (
      new Set(draft.departures.map((departure) => departure.departureDate)).size
        !== draft.departures.length
    ) {
      setFormError('Each departure date can only be added once.')
      return
    }

    setSaving(true)
    try {
      const request = buildPackageRequest(draft)
      if (packageId === null) {
        await createPackage(request)
      } else {
        await updatePackage(packageId, request)
      }
      showToast(isEditing ? 'Package changes saved.' : 'Package created.', 'success')
      onSaved()
    } catch (error) {
      showToast(
        error instanceof Error ? error.message : 'Could not save this package.',
        'error',
      )
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <PageHeader
        title={isEditing ? 'Edit package' : 'New package'}
        subtitle={isEditing ? 'Update package details and included items.' : 'Create a travel package.'}
        actions={
          <Button variant="secondary" onClick={onCancel}>
            Back to packages
          </Button>
        }
      />

      <form className="hotel-detail" onSubmit={submit}>
        <div className="hotel-detail__main">
          <section aria-labelledby="package-details">
            <h2 id="package-details">Details</h2>
            <div className="search-bar__fields">
              <FormField id="package-title" label="Package name" required>
                <Input
                  id="package-title"
                  value={draft.title}
                  onChange={(event) => setField('title', event.target.value)}
                  maxLength={160}
                  required
                />
              </FormField>
              <FormField id="package-destination" label="Destination" required>
                <Input
                  id="package-destination"
                  value={draft.destination}
                  onChange={(event) => setField('destination', event.target.value)}
                  maxLength={120}
                  required
                />
              </FormField>
              <FormField id="package-duration" label="Duration (days)" required>
                <Input
                  id="package-duration"
                  type="number"
                  min="1"
                  step="1"
                  value={draft.durationDays}
                  onChange={(event) => setField('durationDays', event.target.value)}
                  required
                />
              </FormField>
              <FormField
                id="package-price"
                label={`Price per person (${draft.currency})`}
                required
              >
                <Input
                  id="package-price"
                  type="number"
                  min="0.01"
                  step="0.01"
                  value={draft.pricePerPerson}
                  onChange={(event) => setField('pricePerPerson', event.target.value)}
                  required
                />
              </FormField>
              <FormField id="package-description" label="Description">
                <Textarea
                  id="package-description"
                  value={draft.description}
                  onChange={(event) => setField('description', event.target.value)}
                  rows={4}
                />
              </FormField>
            </div>
          </section>

          <section aria-labelledby="package-flights">
            <div className="filter-panel__header">
              <h2 id="package-flights">Flights</h2>
              <Button
                variant="secondary"
                size="sm"
                onClick={() =>
                  setDraft((current) => ({
                    ...current,
                    flights: [
                      ...current.flights,
                      { flightId: '', origin: '', destination: '', airline: '' },
                    ],
                  }))
                }
              >
                Add flight
              </Button>
            </div>
            {draft.flights.length === 0 ? (
              <p className="field__hint">Flights are optional. Add one or more manual flight legs.</p>
            ) : null}
            {draft.flights.map((flight, index) => (
              <div className="search-bar__fields" key={`flight-${index}`}>
                <FormField
                  id={`flight-id-${index}`}
                  label={`Flight ID ${index + 1} (optional)`}
                  hint="Optional reference only; flight catalog selection is not available yet."
                >
                  <Input
                    id={`flight-id-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    value={flight.flightId}
                    onChange={(event) => setFlightField(index, 'flightId', event.target.value)}
                  />
                </FormField>
                <FormField id={`flight-origin-${index}`} label={`Origin ${index + 1}`}>
                  <Input
                    id={`flight-origin-${index}`}
                    value={flight.origin}
                    onChange={(event) => setFlightField(index, 'origin', event.target.value)}
                    maxLength={120}
                  />
                </FormField>
                <FormField id={`flight-destination-${index}`} label={`Destination ${index + 1}`}>
                  <Input
                    id={`flight-destination-${index}`}
                    value={flight.destination}
                    onChange={(event) => setFlightField(index, 'destination', event.target.value)}
                    maxLength={120}
                  />
                </FormField>
                <FormField id={`flight-airline-${index}`} label={`Airline ${index + 1}`}>
                  <Input
                    id={`flight-airline-${index}`}
                    value={flight.airline}
                    onChange={(event) => setFlightField(index, 'airline', event.target.value)}
                    maxLength={120}
                  />
                </FormField>
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label={`Remove flight ${index + 1}`}
                  onClick={() =>
                    setDraft((current) => ({
                      ...current,
                      flights: current.flights.filter((_, row) => row !== index),
                    }))
                  }
                >
                  Remove
                </Button>
              </div>
            ))}
          </section>

          <section aria-labelledby="package-departures">
            <div className="filter-panel__header">
              <h2 id="package-departures">Departure dates and capacity</h2>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setDraft((current) => ({
                  ...current,
                  departures: [...current.departures, { departureDate: '', capacity: '' }],
                }))}
              >
                Add departure
              </Button>
            </div>
            {draft.departures.map((departure, index) => (
              <div className="search-bar__fields" key={`departure-${index}`}>
                <FormField
                  id={`departure-date-${index}`}
                  label={`Departure date ${index + 1}`}
                  required
                >
                  <Input
                    id={`departure-date-${index}`}
                    type="date"
                    min={localTomorrow()}
                    value={departure.departureDate}
                    onChange={(event) =>
                      setDepartureField(index, 'departureDate', event.target.value)
                    }
                    required
                  />
                </FormField>
                <FormField
                  id={`departure-capacity-${index}`}
                  label={`Maximum travelers ${index + 1}`}
                  required
                >
                  <Input
                    id={`departure-capacity-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    value={departure.capacity}
                    onChange={(event) =>
                      setDepartureField(index, 'capacity', event.target.value)
                    }
                    required
                  />
                </FormField>
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label={`Remove departure ${index + 1}`}
                  onClick={() =>
                    setDraft((current) => ({
                      ...current,
                      departures: current.departures.filter((_, row) => row !== index),
                    }))
                  }
                >
                  Remove
                </Button>
              </div>
            ))}
          </section>

          <section aria-labelledby="package-hotels">
            <div className="filter-panel__header">
              <h2 id="package-hotels">Hotels</h2>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setDraft((current) => ({
                  ...current,
                  hotels: [...current.hotels, { hotelId: '', nights: '' }],
                }))}
              >
                Add hotel
              </Button>
            </div>
            {draft.hotels.map((hotel, index) => (
              <div className="search-bar__fields" key={`hotel-${index}`}>
                <FormField id={`hotel-id-${index}`} label={`Hotel ID ${index + 1}`} required>
                  <Input
                    id={`hotel-id-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    value={hotel.hotelId}
                    onChange={(event) => setHotelField(index, 'hotelId', event.target.value)}
                    required
                  />
                </FormField>
                <FormField id={`hotel-nights-${index}`} label={`Nights ${index + 1}`} required>
                  <Input
                    id={`hotel-nights-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    value={hotel.nights}
                    onChange={(event) => setHotelField(index, 'nights', event.target.value)}
                    required
                  />
                </FormField>
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label={`Remove hotel ${index + 1}`}
                  onClick={() =>
                    setDraft((current) => ({
                      ...current,
                      hotels: current.hotels.filter((_, row) => row !== index),
                    }))
                  }
                >
                  Remove
                </Button>
              </div>
            ))}
          </section>

          <section aria-labelledby="package-activities">
            <div className="filter-panel__header">
              <h2 id="package-activities">Activities</h2>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setDraft((current) => ({
                  ...current,
                  activities: [...current.activities, { activityId: '', dayNumber: '' }],
                }))}
              >
                Add activity
              </Button>
            </div>
            {draft.activities.map((activity, index) => (
              <div className="search-bar__fields" key={`activity-${index}`}>
                <FormField
                  id={`activity-id-${index}`}
                  label={`Activity ID ${index + 1}`}
                  hint="Use an ID shown in the activity catalog."
                  required
                >
                  <Input
                    id={`activity-id-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    value={activity.activityId}
                    onChange={(event) => setActivityField(index, 'activityId', event.target.value)}
                    required
                  />
                </FormField>
                <FormField
                  id={`activity-day-${index}`}
                  label={`Day number ${index + 1}`}
                  required
                >
                  <Input
                    id={`activity-day-${index}`}
                    type="number"
                    min="1"
                    step="1"
                    max={draft.durationDays || undefined}
                    value={activity.dayNumber}
                    onChange={(event) => setActivityField(index, 'dayNumber', event.target.value)}
                    required
                  />
                </FormField>
                <Button
                  variant="ghost"
                  size="sm"
                  aria-label={`Remove activity ${index + 1}`}
                  onClick={() =>
                    setDraft((current) => ({
                      ...current,
                      activities: current.activities.filter((_, row) => row !== index),
                    }))
                  }
                >
                  Remove
                </Button>
              </div>
            ))}
          </section>

          {formError ? (
            <p className="field__error" role="alert">
              {formError}
            </p>
          ) : null}
        </div>

        <aside className="hotel-detail__rail">
          <div className="booking-rail">
            <h2 className="booking-rail__title">Publishing</h2>
            <p className="booking-rail__note">
              Packages are automatically removed from sale when their final departure date arrives.
              Prices use the package currency shown above.
            </p>
            <Button variant="accent" block type="submit" loading={saving}>
              {isEditing ? 'Save changes' : 'Save package'}
            </Button>
            <Button
              variant="secondary"
              block
              disabled={saving}
              onClick={onCancel}
              style={{ marginTop: 'var(--space-2)' }}
            >
              Discard
            </Button>
          </div>
        </aside>
      </form>
    </>
  )
}
