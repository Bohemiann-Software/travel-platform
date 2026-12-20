import { useState } from 'react'
import { adminApi, type Activity } from '../../api/admin'
import { RouteMap } from '../../components/map/RouteMap'
import { PictureUpload } from './PictureUpload'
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
  getAdminHotelCatalog,
  searchHotels,
  storeHotelFromSearch,
  type HotelSearchQuery,
  type HotelSummary,
} from '../../api/hotels'
import {
  searchFlights,
  type FlightSearchQuery,
  type FlightSearchResult,
} from '../../api/flights'
import {
  createPackage,
  getPackageById,
  getPackageItinerary,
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
import { AirportInput } from '../flights/AirportInput'
import { PackageDays } from '../packages/PackageDays'

interface AdminPackageFormProps {
  packageId: number | null
  onCancel: () => void
  onSaved: () => void
}

interface HotelDraft {
  hotelId: string
  hotelName: string
  hotelCity: string
  searchCity: string
  nights: string
  latitude: string
  longitude: string
  startTime: string
  description: string
  /** One address on each line. */
  photoUrls: string
}

interface ActivityDraft {
  activityId: string
  /** The activity is written here and added to the catalogue when the package is saved. */
  isNew: boolean
  city: string
  durationMinutes: string
  price: string
  dayNumber: string
  latitude: string
  longitude: string
  startTime: string
  description: string
  photoUrls: string
  /** The name of the activity, when it is known (an activity that was saved before); only for the preview. */
  name: string
}

interface FlightDraft {
  flightId: string
  source: string
  offerId: string
  origin: string
  destination: string
  airline: string
  flightNumber: string
  departureAt: string
  arrivalAt: string
  durationMinutes: string
  stops: string
  searchOrigin: string
  searchDestination: string
  searchDate: string
  legacy: boolean
}

type PackageItemDraft =
  | ({ kind: 'hotel' } & HotelDraft)
  | ({ kind: 'activity' } & ActivityDraft)
  | ({ kind: 'flight' } & FlightDraft)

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
  featured: boolean
  discountPercent: string
  departures: DepartureDraft[]
  items: PackageItemDraft[]
  /** What is written about each day, by day number. */
  days: Record<number, { title: string; body: string }>
}

interface HotelSearchState {
  loading: boolean
  selectingId: string | null
  error: string | null
  query: HotelSearchQuery | null
  results: HotelSummary[]
}

interface FlightSearchState {
  loading: boolean
  error: string | null
  results: FlightSearchResult | null
}

const NEW_ACTIVITY = 'new'

function packageToDraft(packageItem: PackageResponse | null): PackageDraft {
  return {
    title: packageItem?.title ?? '',
    destination: packageItem?.destination ?? '',
    description: packageItem?.description ?? '',
    durationDays: packageItem?.durationDays.toString() ?? '',
    // the form holds the price before the discount; the response gives the one after it
    pricePerPerson: (packageItem?.originalPricePerPerson ?? packageItem?.pricePerPerson)?.toString() ?? '',
    featured: packageItem?.featured ?? false,
    discountPercent: packageItem?.discountPercent?.toString() ?? '',
    currency: packageItem?.currency ?? 'EUR',
    departures: (packageItem?.departures ?? []).map((departure) => ({
      departureDate: departure.departureDate,
      capacity: departure.capacity.toString(),
    })),
    days: Object.fromEntries(
      (packageItem?.days ?? []).map((day) => [day.dayNumber, { title: day.title ?? '', body: day.body ?? '' }]),
    ),
    items: packageItem
      ? getPackageItinerary(packageItem).map((entry) => {
          if (entry.kind === 'flight') {
            return {
              kind: entry.kind,
              flightId: entry.flight.flightId?.toString() ?? '',
              source: entry.flight.source ?? '',
              offerId: entry.flight.offerId ?? '',
              origin: entry.flight.origin ?? '',
              destination: entry.flight.destination ?? '',
              airline: entry.flight.airline ?? '',
              flightNumber: entry.flight.flightNumber ?? '',
              departureAt: entry.flight.departureAt ?? '',
              arrivalAt: entry.flight.arrivalAt ?? '',
              durationMinutes: entry.flight.durationMinutes?.toString() ?? '',
              stops: entry.flight.stops?.toString() ?? '',
              searchOrigin: entry.flight.origin ?? '',
              searchDestination: entry.flight.destination ?? '',
              searchDate: entry.flight.departureAt?.slice(0, 10) ?? '',
              legacy: !entry.flight.offerId && Boolean(
                entry.flight.flightId
                  || entry.flight.origin
                  || entry.flight.destination
                  || entry.flight.airline,
              ),
            }
          }
          if (entry.kind === 'hotel') {
            return {
              kind: entry.kind,
              hotelId: entry.hotel.hotelId.toString(),
              hotelName: entry.hotel.name ?? '',
              hotelCity: '',
              searchCity: packageItem.destination,
              nights: entry.hotel.nights.toString(),
              latitude: entry.hotel.latitude?.toString() ?? '',
              longitude: entry.hotel.longitude?.toString() ?? '',
              startTime: entry.hotel.startTime?.slice(0, 5) ?? '',
              description: entry.hotel.description ?? '',
              photoUrls: (entry.hotel.photoUrls ?? []).join('\n'),
            }
          }
          return {
            kind: entry.kind,
            activityId: entry.activity.activityId.toString(),
            isNew: false,
            city: '',
            durationMinutes: '',
            price: '',
            dayNumber: entry.activity.dayNumber.toString(),
            latitude: entry.activity.latitude?.toString() ?? '',
            longitude: entry.activity.longitude?.toString() ?? '',
            startTime: entry.activity.startTime?.slice(0, 5) ?? '',
            description: entry.activity.description ?? '',
            photoUrls: (entry.activity.photoUrls ?? []).join('\n'),
            name: entry.activity.name ?? '',
          }
        })
      : [],
  }
}

function PlaceFields({
  prefix,
  kindLabel,
  itemNumber,
  item,
  onChange,
}: {
  prefix: string
  kindLabel: string
  itemNumber: number
  item: { latitude: string; longitude: string; startTime: string }
  onChange: (field: 'latitude' | 'longitude' | 'startTime', value: string) => void
}) {
  const problem = placeProblem(item)
  const [picking, setPicking] = useState(false)
  const placed = item.latitude.trim() !== '' && item.longitude.trim() !== '' && !problem
  const here = placed ? { lat: Number(item.latitude), lon: Number(item.longitude) } : null
  return (
    <>
      <div className="admin-actions">
        <Button variant="secondary" size="sm" onClick={() => setPicking((open) => !open)}>
          {picking ? `Close the map ${itemNumber}` : `Pick ${kindLabel.toLowerCase()} ${itemNumber} on the map`}
        </Button>
      </div>
      {picking ? (
        <div className="admin-pick-map">
          <p className="field__hint">Click the map where the place is. The latitude and longitude below are filled in.</p>
          <RouteMap
            pins={here ? [{ id: 'picked', label: `${kindLabel} ${itemNumber}`, lat: here.lat, lon: here.lon, tone: kindLabel === 'Hotel' ? 'hotel' : 'stop' }] : []}
            arc={false}
            center={{ ...(here ?? { lat: 41.0082, lon: 28.9784 }), zoom: here ? 14 : 4 }}
            description={`Map to pick the place of ${kindLabel.toLowerCase()} ${itemNumber}`}
            height={280}
            onMapClick={(point) => {
              onChange('latitude', point.lat.toFixed(5))
              onChange('longitude', point.lon.toFixed(5))
            }}
          />
        </div>
      ) : null}
      <FormField
        id={`${prefix}-latitude`}
        label={`${kindLabel} latitude ${itemNumber}`}
        hint="Optional. In Google Maps, right-click the place and click the numbers to copy them."
        error={problem ?? undefined}
      >
        <Input
          id={`${prefix}-latitude`}
          inputMode="decimal"
          placeholder="41.0082"
          value={item.latitude}
          onChange={(event) => onChange('latitude', event.target.value)}
        />
      </FormField>
      <FormField id={`${prefix}-longitude`} label={`${kindLabel} longitude ${itemNumber}`}>
        <Input
          id={`${prefix}-longitude`}
          inputMode="decimal"
          placeholder="28.9784"
          value={item.longitude}
          onChange={(event) => onChange('longitude', event.target.value)}
        />
      </FormField>
      <FormField
        id={`${prefix}-time`}
        label={`${kindLabel} time ${itemNumber}`}
        hint="Optional. The order above decides the numbers on the map, not the time."
      >
        <Input
          id={`${prefix}-time`}
          type="time"
          value={item.startTime}
          onChange={(event) => onChange('startTime', event.target.value)}
        />
      </FormField>
    </>
  )
}

/** What the traveller reads about a stay or an activity: a description, and photos by their addresses. */
function ItemTextFields({
  prefix,
  label,
  item,
  onChange,
}: {
  prefix: string
  label: string
  item: { description: string; photoUrls: string }
  onChange: (field: 'description' | 'photoUrls', value: string) => void
}) {
  const problem = photoProblem(item.photoUrls)
  return (
    <>
      <FormField id={`${prefix}-description`} label={`${label} description`} hint="Optional. Shown on the day of the package.">
        <Textarea
          id={`${prefix}-description`}
          rows={3}
          maxLength={4000}
          value={item.description}
          onChange={(event) => onChange('description', event.target.value)}
        />
      </FormField>
      <FormField
        id={`${prefix}-photos`}
        label={`${label} photos`}
        hint="Optional. Upload pictures, or put an address (https://…) on each line; up to 12. The first one is shown first."
        error={problem ?? undefined}
      >
        <Textarea
          id={`${prefix}-photos`}
          rows={3}
          value={item.photoUrls}
          onChange={(event) => onChange('photoUrls', event.target.value)}
        />
      </FormField>
      <div className="admin-actions">
        <PictureUpload
          label={`Upload a photo for ${label}`}
          onUploaded={(url) => onChange('photoUrls', [item.photoUrls.trim(), url].filter(Boolean).join('\n'))}
        />
      </div>
    </>
  )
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

function addDays(date: string, days: number): string {
  const value = new Date(`${date}T00:00:00Z`)
  value.setUTCDate(value.getUTCDate() + days)
  return value.toISOString().slice(0, 10)
}

/** The optional place and time of a stop; a stop needs both numbers or neither to be drawn on the map. */
/** The description and the photo addresses (one on each line) of a stay or an activity. */
function textsOf(item: { description: string; photoUrls: string }) {
  const photoUrls = photoLines(item.photoUrls)
  return { description: optionalText(item.description) ?? undefined, photoUrls: photoUrls.length > 0 ? photoUrls : undefined }
}

function photoLines(text: string): string[] {
  return text
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean)
}

function photoProblem(text: string): string | null {
  const lines = photoLines(text)
  if (lines.length > 12) return 'Give 12 photos at most.'
  return lines.some((line) => !/^(https?:\/\/|\/uploads\/)\S+$/.test(line)) ? 'Each photo must be an uploaded picture or an address that starts with http:// or https://.' : null
}

function placeOf(item: { latitude: string; longitude: string; startTime: string }) {
  const hasPlace = item.latitude.trim() !== '' && item.longitude.trim() !== ''
  return {
    latitude: hasPlace ? Number(item.latitude) : null,
    longitude: hasPlace ? Number(item.longitude) : null,
    startTime: item.startTime.trim() || null,
  }
}

function placeProblem(item: { latitude: string; longitude: string }): string | null {
  const lat = item.latitude.trim()
  const lon = item.longitude.trim()
  if (lat === '' && lon === '') return null
  if (lat === '' || lon === '') return 'Give both the latitude and the longitude, or leave both empty.'
  const latitude = Number(lat)
  const longitude = Number(lon)
  if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90) return 'Latitude is a number from -90 to 90.'
  if (!Number.isFinite(longitude) || longitude < -180 || longitude > 180) return 'Longitude is a number from -180 to 180.'
  return null
}

/** The package as the traveller will see it, built from what is in the form now, for the preview. */
function previewOf(draft: PackageDraft): PackageResponse {
  const request = buildPackageRequest(draft)
  const names = new Map<string, string>()
  for (const item of draft.items) {
    if (item.kind === 'hotel') names.set(`h${item.hotelId}`, item.hotelName)
    if (item.kind === 'activity') names.set(`a${item.isNew ? -(draft.items.indexOf(item) + 1) : item.activityId}`, item.name)
  }
  return {
    id: 0,
    title: request.title,
    destination: request.destination,
    durationDays: Number.isFinite(request.durationDays) && request.durationDays > 0 ? request.durationDays : 1,
    pricePerPerson: Number.isFinite(request.pricePerPerson) ? request.pricePerPerson : 0,
    currency: request.currency,
    flights: request.flights,
    hotels: (request.hotels ?? []).filter((hotel) => Number.isFinite(hotel.hotelId) && hotel.nights > 0).map((hotel) => ({
      ...hotel,
      name: names.get(`h${hotel.hotelId}`) || undefined,
    })),
    activities: (request.activities ?? []).filter((activity) => Number.isFinite(activity.activityId) && activity.dayNumber > 0).map((activity) => ({
      ...activity,
      name: names.get(`a${activity.activityId}`) || undefined,
    })),
    days: request.days,
  }
}

/** The id of the activity of a row: the chosen one, the one just created, or (for the preview only) a stand-in. */
function activityIdOf(item: ActivityDraft, index: number, created: Map<number, number>): number {
  if (!item.isNew) return Number(item.activityId)
  return created.get(index) ?? -(index + 1)
}

function buildPackageRequest(draft: PackageDraft, created: Map<number, number> = new Map()): PackageRequest {
  const flights: PackageFlight[] = draft.items.flatMap((item, displayOrder) =>
    item.kind === 'flight' &&
    (item.offerId.trim() || item.legacy || item.flightId.trim())
      ? [{
          flightId: item.flightId.trim() ? Number(item.flightId) : null,
          source: optionalText(item.source),
          offerId: optionalText(item.offerId),
          origin: optionalText(item.origin),
          destination: optionalText(item.destination),
          airline: optionalText(item.airline),
          flightNumber: optionalText(item.flightNumber),
          departureAt: optionalText(item.departureAt),
          arrivalAt: optionalText(item.arrivalAt),
          durationMinutes: item.durationMinutes ? Number(item.durationMinutes) : null,
          stops: item.stops ? Number(item.stops) : null,
          displayOrder,
        }]
      : [],
  )
  const departures: PackageDeparture[] = draft.departures.map((departure) => ({
    departureDate: departure.departureDate,
    capacity: Number(departure.capacity),
  }))
  const hotels: PackageHotel[] = draft.items.flatMap((item, displayOrder) =>
    item.kind === 'hotel'
      ? [{ hotelId: Number(item.hotelId), nights: Number(item.nights), displayOrder, ...placeOf(item), ...textsOf(item) }]
      : [],
  )
  const activities: PackageActivity[] = draft.items.flatMap((item, displayOrder) =>
    item.kind === 'activity'
      ? [{ activityId: activityIdOf(item, displayOrder, created), dayNumber: Number(item.dayNumber), displayOrder, ...placeOf(item), ...textsOf(item) }]
      : [],
  )

  const dayTexts = Object.entries(draft.days)
    .map(([day, text]) => ({ dayNumber: Number(day), title: optionalText(text.title), body: optionalText(text.body) }))
    .filter((day) => (day.title || day.body) && day.dayNumber >= 1 && day.dayNumber <= Number(draft.durationDays))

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
    days: dayTexts.length > 0 ? dayTexts : undefined,
    featured: draft.featured || undefined,
    discountPercent: draft.discountPercent.trim() ? Number(draft.discountPercent) : undefined,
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
  const [hotelSearches, setHotelSearches] = useState<Record<number, HotelSearchState>>({})
  const [flightSearches, setFlightSearches] = useState<Record<number, FlightSearchState>>({})
  const hotelCatalog = useAsync(getAdminHotelCatalog, [])
  // the catalogue is only fetched once the package has an activity to choose
  const hasActivity = draft.items.some((item) => item.kind === 'activity')
  const activityCatalog = useAsync(
    () => adminApi.activities(0).catch(() => ({ items: [] as Activity[], totalPages: 0 })),
    [],
    { enabled: hasActivity },
  )
  const { showToast } = useToast()
  const isEditing = packageId !== null

  const setField = (
    field: keyof Omit<PackageDraft, 'departures' | 'items' | 'days' | 'featured'>,
    value: string,
  ) => {
    if (field === 'destination') {
      setHotelSearches({})
      setDraft((current) => ({
        ...current,
        destination: value,
        items: current.items.map((item) =>
          item.kind === 'hotel' && item.searchCity === current.destination
            ? { ...item, searchCity: value }
            : item,
        ),
      }))
      return
    }
    setDraft((current) => ({ ...current, [field]: value }))
  }

  const setFlightSearchField = (
    index: number,
    field: 'searchOrigin' | 'searchDestination' | 'searchDate',
    value: string,
  ) => {
    setFlightSearches((current) => ({
      ...current,
      [index]: { loading: false, error: null, results: null },
    }))
    setDraft((current) => ({
      ...current,
      items: current.items.map((item, row) =>
        row === index && item.kind === 'flight'
          ? {
              ...item,
              [field]: value,
              flightId: '',
              source: '',
              offerId: '',
              origin: '',
              destination: '',
              airline: '',
              flightNumber: '',
              departureAt: '',
              arrivalAt: '',
              durationMinutes: '',
              stops: '',
              legacy: false,
            }
          : item,
      ),
    }))
  }

  const setHotelField = (index: number, field: keyof HotelDraft, value: string) => {
    if (field === 'hotelId' || field === 'nights' || field === 'searchCity') {
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: null,
          query: null,
          results: [],
        },
      }))
    }
    setDraft((current) => ({
      ...current,
      items: current.items.map((item, row) =>
        row === index && item.kind === 'hotel' ? { ...item, [field]: value } : item,
      ),
    }))
  }

  const chooseActivity = (index: number, value: string) => {
    const known = (activityCatalog.data?.items ?? []).find((activity) => String(activity.id) === value)
    setDraft((current) => ({
      ...current,
      items: current.items.map((item, row) =>
        row === index && item.kind === 'activity'
          ? value === NEW_ACTIVITY
            ? { ...item, isNew: true, activityId: '', name: '' , city: item.city || current.destination }
            : { ...item, isNew: false, activityId: value, name: known?.name ?? '', description: item.description || (known?.description ?? '') }
          : item,
      ),
    }))
  }

  const setActivityField = (index: number, field: keyof ActivityDraft, value: string) => {
    setDraft((current) => ({
      ...current,
      items: current.items.map((item, row) =>
        row === index && item.kind === 'activity' ? { ...item, [field]: value } : item,
      ),
    }))
  }

  const addItineraryItem = (kind: PackageItemDraft['kind']) => {
    setHotelSearches({})
    setFlightSearches({})
    setDraft((current) => ({
      ...current,
      items: [
        ...current.items,
        kind === 'flight'
          ? {
              kind,
              flightId: '',
              source: '',
              offerId: '',
              origin: '',
              destination: '',
              airline: '',
              flightNumber: '',
              departureAt: '',
              arrivalAt: '',
              durationMinutes: '',
              stops: '',
              searchOrigin: '',
              searchDestination: '',
              searchDate: '',
              legacy: false,
            }
          : kind === 'hotel'
            ? {
                kind,
                hotelId: '',
                hotelName: '',
                hotelCity: '',
                searchCity: current.destination,
                nights: '',
                latitude: '',
                longitude: '',
                startTime: '',
                description: '',
                photoUrls: '',
              }
            : {
                kind,
                activityId: '',
                isNew: false,
                city: '',
                durationMinutes: '120',
                price: '0',
                dayNumber: '',
                latitude: '',
                longitude: '',
                startTime: '',
                description: '',
                photoUrls: '',
                name: '',
              },
      ],
    }))
  }

  const moveItineraryItem = (index: number, offset: -1 | 1) => {
    setHotelSearches({})
    setFlightSearches({})
    setDraft((current) => {
      const target = index + offset
      if (target < 0 || target >= current.items.length) return current
      const items = [...current.items]
      ;[items[index], items[target]] = [items[target], items[index]]
      return { ...current, items }
    })
  }

  const removeItineraryItem = (index: number) => {
    setHotelSearches({})
    setFlightSearches({})
    setDraft((current) => ({
      ...current,
      items: current.items.filter((_, row) => row !== index),
    }))
  }

  const searchHotelForItem = async (index: number, item: HotelDraft) => {
    const departureDate = draft.departures.find((departure) => departure.departureDate)?.departureDate
    const nights = Number(item.nights)
    if (
      !item.searchCity.trim()
      || !departureDate
      || !Number.isSafeInteger(nights)
      || nights < 1
    ) {
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: 'Enter a hotel city, a departure date, and hotel nights first.',
          query: null,
          results: [],
        },
      }))
      return
    }

    const query: HotelSearchQuery = {
      city: item.searchCity.trim(),
      checkIn: departureDate,
      checkOut: addDays(departureDate, nights),
      adults: 1,
      rooms: 1,
      currency: draft.currency,
      sort: 'NAME_ASC',
      page: 0,
      size: 8,
    }
    setHotelSearches((current) => ({
      ...current,
      [index]: { loading: true, selectingId: null, error: null, query, results: [] },
    }))
    try {
      const response = await searchHotels(query)
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: null,
          query,
          results: response.content,
        },
      }))
    } catch (error) {
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: error instanceof Error ? error.message : 'Could not search hotels.',
          query,
          results: [],
        },
      }))
    }
  }

  const selectHotelResult = async (index: number, hotel: HotelSummary) => {
    const search = hotelSearches[index]
    if (!search?.query) return
    setHotelSearches((current) => ({
      ...current,
      [index]: { ...search, selectingId: hotel.externalId, error: null },
    }))
    try {
      const selected = hotel.hotelId
        ? hotel
        : await storeHotelFromSearch({
            source: hotel.source,
            externalId: hotel.externalId,
            search: search.query,
          })
      if (!selected.hotelId) {
        throw new Error('The selected hotel was not saved to the local catalog.')
      }
      setHotelField(index, 'hotelId', String(selected.hotelId))
      setHotelField(index, 'hotelName', selected.name)
      setHotelField(index, 'hotelCity', selected.city ?? '')
      setHotelSearches((current) => ({
        ...current,
        [index]: { ...search, selectingId: null, error: null },
      }))
      hotelCatalog.reload()
    } catch (error) {
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          ...search,
          selectingId: null,
          error: error instanceof Error ? error.message : 'Could not save this hotel.',
        },
      }))
    }
  }

  const searchFlightsForItem = async (index: number, item: FlightDraft) => {
    if (
      !/^[A-Z]{3}$/.test(item.searchOrigin)
      || !/^[A-Z]{3}$/.test(item.searchDestination)
      || !item.searchDate
    ) {
      setFlightSearches((current) => ({
        ...current,
        [index]: { loading: false, error: 'Choose a departure, destination, and date.', results: null },
      }))
      return
    }

    const query: FlightSearchQuery = {
      origin: item.searchOrigin,
      destination: item.searchDestination,
      departureDate: item.searchDate,
      adults: 1,
      children: 0,
      infants: 0,
      cabinClass: 'ECONOMY',
      airlines: [],
      departureTimes: [],
      sort: 'PRICE_ASC',
      page: 0,
      size: 8,
    }
    setFlightSearches((current) => ({
      ...current,
      [index]: { loading: true, error: null, results: null },
    }))
    try {
      const results = await searchFlights(query)
      setFlightSearches((current) => ({
        ...current,
        [index]: { loading: false, error: null, results },
      }))
    } catch (error) {
      setFlightSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          error: error instanceof Error ? error.message : 'Could not search flights.',
          results: null,
        },
      }))
    }
  }

  const selectFlightOffer = (index: number, offer: FlightSearchResult['content'][number]) => {
    const slice = offer.slices[0]
    const segments = slice?.segments ?? []
    if (!slice || segments.length === 0) {
      setFlightSearches((current) => ({
        ...current,
        [index]: { ...current[index], error: 'This flight has no itinerary details.' },
      }))
      return
    }
    const firstSegment = segments[0]
    const lastSegment = segments[segments.length - 1]
    setDraft((current) => ({
      ...current,
      items: current.items.map((item, row) =>
        row === index && item.kind === 'flight'
          ? {
              ...item,
              flightId: '',
              source: offer.source,
              offerId: offer.offerId,
              origin: slice.originCode,
              destination: slice.destinationCode,
              airline: offer.airlineName,
              flightNumber: segments
                .map((segment) => `${segment.carrierCode}${segment.flightNumber}`)
                .join(' / '),
              departureAt: slice.departingAtLocal ?? firstSegment.departingAtLocal,
              arrivalAt: slice.arrivingAtLocal ?? lastSegment.arrivingAtLocal,
              durationMinutes: String(slice.durationMinutes),
              stops: String(slice.stops),
              searchOrigin: slice.originCode,
              searchDestination: slice.destinationCode,
              searchDate: slice.departingAtLocal.slice(0, 10),
              legacy: false,
            }
          : item,
      ),
    }))
  }

  const setDepartureField = (
    index: number,
    field: keyof DepartureDraft,
    value: string,
  ) => {
    if (field === 'departureDate') setHotelSearches({})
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
    if (draft.discountPercent.trim() && !(Number.isInteger(Number(draft.discountPercent)) && Number(draft.discountPercent) >= 1 && Number(draft.discountPercent) <= 90)) {
      setFormError('The discount must be a whole number from 1 to 90, or empty.')
      return
    }
    if (
      draft.items.some(
        (item) => item.kind === 'activity' && Number(item.dayNumber) > durationDays,
      )
    ) {
      setFormError('Activity day must be within the package duration.')
      return
    }
    const badPhotos = draft.items.find((item) => item.kind !== 'flight' && photoProblem(item.photoUrls))
    if (badPhotos && badPhotos.kind !== 'flight') {
      setFormError(photoProblem(badPhotos.photoUrls))
      return
    }
    if (draft.items.some((item) => item.kind !== 'flight' && placeProblem(item))) {
      setFormError('Check the latitude and longitude of the stops: give both numbers or leave both empty.')
      return
    }
    if (
      draft.items.some(
        (item) =>
          item.kind === 'flight' &&
          item.flightId.trim() &&
          (!Number.isSafeInteger(Number(item.flightId)) || Number(item.flightId) < 1),
      )
    ) {
      setFormError('Flight IDs must be positive whole numbers.')
      return
    }
    if (
      draft.items.some(
        (item) =>
          item.kind === 'flight'
          && !item.offerId.trim()
          && !item.legacy
          && !item.flightId.trim(),
      )
    ) {
      setFormError('Select each new flight from the search results.')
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
      // an activity written in this form is added to the catalogue first, then the package uses its id
      const created = new Map<number, number>()
      for (const [index, item] of draft.items.entries()) {
        if (item.kind === 'activity' && item.isNew) {
          const saved = await adminApi.createActivity({
            name: item.name.trim(),
            city: item.city.trim(),
            description: optionalText(item.description),
            durationMinutes: Number(item.durationMinutes),
            price: Number(item.price || 0),
            currency: draft.currency,
          })
          created.set(index, saved.id)
        }
      }
      const request = buildPackageRequest(draft, created)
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
              <FormField
                id="package-discount"
                label="Discount (%)"
                hint="Optional, 1 to 90. The price above is the price before the discount; travellers pay less and see the old price struck through."
              >
                <Input
                  id="package-discount"
                  type="number"
                  min="1"
                  max="90"
                  step="1"
                  value={draft.discountPercent}
                  onChange={(event) => setField('discountPercent', event.target.value)}
                />
                <span className="discount-chips" role="group" aria-label="Quick discounts">
                  {[0, 5, 10, 15, 20, 30, 50].map((value) => (
                    <button
                      key={value}
                      type="button"
                      className={`leg-chip${String(value || '') === draft.discountPercent ? ' leg-chip--active' : ''}`}
                      onClick={() => setField('discountPercent', value ? String(value) : '')}
                    >
                      {value === 0 ? 'No discount' : `${value}%`}
                    </button>
                  ))}
                </span>
                {Number(draft.pricePerPerson) > 0 && Number(draft.discountPercent) >= 1 && Number(draft.discountPercent) <= 90 ? (
                  <span className="field__hint">
                    Travellers pay {draft.currency} {(Number(draft.pricePerPerson) * (100 - Number(draft.discountPercent)) / 100).toFixed(2)} per person.
                  </span>
                ) : null}
              </FormField>
              <div className="form-field">
                <label className="admin-check">
                  <input
                    type="checkbox"
                    checked={draft.featured}
                    onChange={(event) => setDraft((current) => ({ ...current, featured: event.target.checked }))}
                  />
                  Show on the opening page
                </label>
              </div>
              <FormField id="package-description" label="Description">
                <Textarea
                  id="package-description"
                  className="textarea--compact"
                  value={draft.description}
                  onChange={(event) => setField('description', event.target.value)}
                  rows={1}
                />
              </FormField>
            </div>
          </section>

          <section aria-labelledby="package-itinerary">
            <div className="filter-panel__header">
              <h2 id="package-itinerary">Package itinerary</h2>
              <div className="package-itinerary__add">
                <Button variant="secondary" size="sm" onClick={() => addItineraryItem('hotel')}>
                  Add hotel
                </Button>
                <Button variant="secondary" size="sm" onClick={() => addItineraryItem('activity')}>
                  Add activity
                </Button>
                <Button variant="secondary" size="sm" onClick={() => addItineraryItem('flight')}>
                  Add flight
                </Button>
              </div>
            </div>
            <p className="field__hint">
              Add hotels, activities and flights in the order they should appear to travelers.
              Use the arrows to change the order.
            </p>
            {draft.items.length === 0 ? (
              <p className="field__hint">No itinerary items added yet.</p>
            ) : null}
            {draft.items.map((item, index) => {
              const itemNumber =
                draft.items.slice(0, index).filter((candidate) => candidate.kind === item.kind)
                  .length + 1
              const itemLabel =
                item.kind === 'flight'
                  ? 'Flight'
                  : item.kind === 'hotel'
                    ? 'Hotel'
                    : 'Activity'
              return (
                <article className="package-itinerary__item" key={`${item.kind}-${itemNumber}`}>
                  <div className="package-itinerary__item-head">
                    <h3>
                      {index + 1}. {itemLabel} {itemNumber}
                    </h3>
                    <div className="package-itinerary__actions">
                      <Button
                        variant="ghost"
                        size="sm"
                        aria-label={`Move ${itemLabel.toLowerCase()} ${itemNumber} up`}
                        disabled={index === 0}
                        onClick={() => moveItineraryItem(index, -1)}
                      >
                        Move up
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        aria-label={`Move ${itemLabel.toLowerCase()} ${itemNumber} down`}
                        disabled={index === draft.items.length - 1}
                        onClick={() => moveItineraryItem(index, 1)}
                      >
                        Move down
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        aria-label={`Remove ${itemLabel.toLowerCase()} ${itemNumber}`}
                        onClick={() => removeItineraryItem(index)}
                      >
                        Remove
                      </Button>
                    </div>
                  </div>
                  <div className="search-bar__fields">
                    {item.kind === 'flight' ? (
                      <>
                        <FormField
                          id={`flight-origin-${itemNumber - 1}`}
                          label={`Origin airport ${itemNumber}`}
                        >
                          <AirportInput
                            id={`flight-origin-${itemNumber - 1}`}
                            value={item.searchOrigin}
                            placeholder="e.g. IST"
                            onChange={(value) =>
                              setFlightSearchField(index, 'searchOrigin', value)
                            }
                          />
                        </FormField>
                        <FormField
                          id={`flight-destination-${itemNumber - 1}`}
                          label={`Destination airport ${itemNumber}`}
                        >
                          <AirportInput
                            id={`flight-destination-${itemNumber - 1}`}
                            value={item.searchDestination}
                            placeholder="e.g. FCO"
                            onChange={(value) =>
                              setFlightSearchField(index, 'searchDestination', value)
                            }
                          />
                        </FormField>
                        <FormField
                          id={`flight-date-${itemNumber - 1}`}
                          label={`Flight departure date ${itemNumber}`}
                        >
                          <Input
                            id={`flight-date-${itemNumber - 1}`}
                            type="date"
                            min={localToday()}
                            value={item.searchDate}
                            onChange={(event) =>
                              setFlightSearchField(index, 'searchDate', event.target.value)
                            }
                          />
                        </FormField>
                        <div className="form-field">
                          <span className="field__label">Available flights</span>
                          <Button
                            type="button"
                            variant="secondary"
                            onClick={() => void searchFlightsForItem(index, item)}
                            disabled={flightSearches[index]?.loading}
                          >
                            {flightSearches[index]?.loading ? 'Searching…' : 'Search flights'}
                          </Button>
                          <span className="field__hint">
                            The selected schedule is saved with the package; the provider offer is not booked or price-locked.
                          </span>
                        </div>
                        {item.offerId ? (
                          <p className="field__hint" role="status">
                            Selected: {item.airline} · {item.flightNumber} · {item.origin} → {item.destination}
                            {item.departureAt ? ` · ${item.departureAt.replace('T', ' ')}` : ''}
                          </p>
                        ) : item.legacy ? (
                          <p className="field__hint">
                            Saved flight details from this older package. Search to replace it with a selectable offer.
                          </p>
                        ) : null}
                        {flightSearches[index]?.error ? (
                          <p className="field__hint" role="alert">{flightSearches[index].error}</p>
                        ) : null}
                        {flightSearches[index]?.results?.fallbackData ? (
                          <p className="field__hint" role="status">
                            Sample flight results are shown because the provider is unavailable.
                          </p>
                        ) : null}
                        {flightSearches[index]?.results ? (
                          <ul className="package-itinerary__choices" aria-label={`Flight search results ${itemNumber}`}>
                            {flightSearches[index].results?.content.map((offer) => {
                              const slice = offer.slices[0]
                              const flightNumbers = slice?.segments
                                .map((segment) => `${segment.carrierCode}${segment.flightNumber}`)
                                .join(' / ')
                              return (
                                <li key={`${offer.source}-${offer.offerId}`}>
                                  <span>
                                    {offer.airlineName} · {flightNumbers || 'Flight details unavailable'}
                                    {slice
                                      ? ` · ${slice.originCode} → ${slice.destinationCode} · ${slice.departingAtLocal}`
                                      : ''}
                                    {` · ${offer.pricePerPassenger} ${offer.currency}`}
                                  </span>
                                  <Button
                                    type="button"
                                    variant="ghost"
                                    size="sm"
                                    onClick={() => selectFlightOffer(index, offer)}
                                  >
                                    Select flight
                                  </Button>
                                </li>
                              )
                            })}
                            {flightSearches[index].results?.content.length === 0 ? (
                              <li>No flights found for this route and date.</li>
                            ) : null}
                          </ul>
                        ) : null}
                      </>
                    ) : item.kind === 'hotel' ? (
                      <>
                        <FormField
                          id={`hotel-select-${itemNumber - 1}`}
                          label={`Hotel ${itemNumber}`}
                          required
                        >
                          <select
                            id={`hotel-select-${itemNumber - 1}`}
                            value={item.hotelId}
                            onChange={(event) => {
                              const selected = hotelCatalog.data?.find(
                                (hotel) => String(hotel.hotelId) === event.target.value,
                              )
                              setHotelField(index, 'hotelId', event.target.value)
                              setHotelField(index, 'hotelName', selected?.name ?? '')
                              setHotelField(index, 'hotelCity', selected?.city ?? '')
                            }}
                            required
                          >
                            <option value="">Choose a saved hotel</option>
                            {item.hotelId
                              && !hotelCatalog.data?.some(
                                (hotel) => String(hotel.hotelId) === item.hotelId,
                              ) ? (
                                <option value={item.hotelId}>
                                  {item.hotelName || `Hotel #${item.hotelId}`}
                                </option>
                              ) : null}
                            {(hotelCatalog.data ?? []).map((hotel) => (
                              <option key={hotel.hotelId} value={hotel.hotelId ?? ''}>
                                {hotel.name} · {hotel.city} · ID {hotel.hotelId}
                              </option>
                            ))}
                          </select>
                        </FormField>
                        {hotelCatalog.loading ? <p className="field__hint">Loading saved hotels…</p> : null}
                        {hotelCatalog.error ? (
                          <p className="field__hint" role="alert">{hotelCatalog.error}</p>
                        ) : null}
                        {hotelCatalog.data?.length === 0 ? (
                          <p className="field__hint">No hotels are saved yet. Search below to add one.</p>
                        ) : null}
                        {item.hotelId ? (
                          <p className="field__hint" role="status">
                            Selected: {item.hotelName || `Hotel #${item.hotelId}`}
                            {item.hotelCity ? ` · ${item.hotelCity}` : ''}
                          </p>
                        ) : null}
                        <div className="package-itinerary__paired-fields">
                          <FormField
                            id={`hotel-city-${itemNumber - 1}`}
                            label={`Hotel city ${itemNumber}`}
                            hint="Hotel results are searched by city."
                          >
                            <Input
                              id={`hotel-city-${itemNumber - 1}`}
                              value={item.searchCity}
                              onChange={(event) =>
                                setHotelField(index, 'searchCity', event.target.value)
                              }
                            />
                          </FormField>
                          <FormField
                            id={`hotel-nights-${itemNumber - 1}`}
                            label={`Nights ${itemNumber}`}
                            required
                          >
                            <Input
                              id={`hotel-nights-${itemNumber - 1}`}
                              type="number"
                              min="1"
                              step="1"
                              value={item.nights}
                              onChange={(event) =>
                                setHotelField(index, 'nights', event.target.value)
                              }
                              required
                            />
                          </FormField>
                        </div>
                        <PlaceFields
                          prefix={`hotel-${itemNumber - 1}`}
                          kindLabel="Hotel"
                          itemNumber={itemNumber}
                          item={item}
                          onChange={(field, value) => setHotelField(index, field, value)}
                        />
                        <ItemTextFields
                          prefix={`hotel-${itemNumber - 1}`}
                          label={`Hotel ${itemNumber}`}
                          item={item}
                          onChange={(field, value) => setHotelField(index, field, value)}
                        />
                        <div className="form-field">
                          <span className="field__label">Find another hotel</span>
                          <Button
                            type="button"
                            variant="secondary"
                            onClick={() => void searchHotelForItem(index, item)}
                            disabled={hotelSearches[index]?.loading || hotelCatalog.loading}
                          >
                            {hotelSearches[index]?.loading ? 'Searching…' : 'Search hotels'}
                          </Button>
                          <span className="field__hint">
                            Searches {item.searchCity || 'the hotel city'} for the first departure and selected number of nights.
                          </span>
                        </div>
                        {hotelSearches[index]?.error ? (
                          <p className="field__hint" role="alert">{hotelSearches[index].error}</p>
                        ) : null}
                        {hotelSearches[index]?.results.length ? (
                          <ul className="package-itinerary__choices" aria-label={`Hotel search results ${itemNumber}`}>
                            {hotelSearches[index].results.map((hotel) => (
                              <li key={`${hotel.source}-${hotel.externalId}`}>
                                <span>
                                  {hotel.name} · {hotel.city || 'Location unavailable'}
                                  {hotel.stars ? ` · ${hotel.stars} stars` : ''}
                                </span>
                                <Button
                                  type="button"
                                  variant="ghost"
                                  size="sm"
                                  disabled={hotelSearches[index].selectingId === hotel.externalId}
                                  onClick={() => void selectHotelResult(index, hotel)}
                                >
                                  {hotelSearches[index].selectingId === hotel.externalId
                                    ? 'Saving…'
                                    : hotel.hotelId
                                      ? 'Select hotel'
                                      : 'Add and select'}
                                </Button>
                              </li>
                            ))}
                          </ul>
                        ) : hotelSearches[index]?.query && !hotelSearches[index].loading ? (
                          <p className="field__hint">No hotels found for this stay.</p>
                        ) : null}
                      </>
                    ) : (
                      <div className="package-itinerary__paired-fields">
                        <FormField
                          id={`activity-id-${itemNumber - 1}`}
                          label={`Activity ${itemNumber}`}
                          hint="Choose one that exists, or write a new one here."
                          required
                        >
                          <select
                            id={`activity-id-${itemNumber - 1}`}
                            className="select"
                            value={item.isNew ? NEW_ACTIVITY : item.activityId}
                            onChange={(event) => chooseActivity(index, event.target.value)}
                            required
                          >
                            <option value="">Choose an activity</option>
                            <option value={NEW_ACTIVITY}>New activity…</option>
                            {item.activityId && !(activityCatalog.data?.items ?? []).some((activity) => String(activity.id) === item.activityId) ? (
                              <option value={item.activityId}>{item.name || `Activity #${item.activityId}`}</option>
                            ) : null}
                            {(activityCatalog.data?.items ?? []).filter((activity) => activity.active).map((activity) => (
                              <option key={activity.id} value={activity.id}>
                                {activity.name} · {activity.city}
                              </option>
                            ))}
                          </select>
                        </FormField>
                        {item.isNew ? (
                          <>
                            <FormField id={`activity-name-${itemNumber - 1}`} label={`Activity name ${itemNumber}`} required>
                              <Input
                                id={`activity-name-${itemNumber - 1}`}
                                maxLength={150}
                                value={item.name}
                                onChange={(event) => setActivityField(index, 'name', event.target.value)}
                                required
                              />
                            </FormField>
                            <FormField id={`activity-city-${itemNumber - 1}`} label={`Activity city ${itemNumber}`} required>
                              <Input
                                id={`activity-city-${itemNumber - 1}`}
                                value={item.city}
                                onChange={(event) => setActivityField(index, 'city', event.target.value)}
                                required
                              />
                            </FormField>
                            <FormField id={`activity-duration-${itemNumber - 1}`} label={`Duration in minutes ${itemNumber}`} required>
                              <Input
                                id={`activity-duration-${itemNumber - 1}`}
                                type="number"
                                min="1"
                                step="1"
                                value={item.durationMinutes}
                                onChange={(event) => setActivityField(index, 'durationMinutes', event.target.value)}
                                required
                              />
                            </FormField>
                            <FormField id={`activity-price-${itemNumber - 1}`} label={`Price of the activity ${itemNumber}`} hint={`In ${draft.currency}. Use 0 when it is in the package price.`}>
                              <Input
                                id={`activity-price-${itemNumber - 1}`}
                                type="number"
                                min="0"
                                step="0.01"
                                value={item.price}
                                onChange={(event) => setActivityField(index, 'price', event.target.value)}
                              />
                            </FormField>
                          </>
                        ) : null}
                        <FormField
                          id={`activity-day-${itemNumber - 1}`}
                          label={`Day number ${itemNumber}`}
                          required
                        >
                          <Input
                            id={`activity-day-${itemNumber - 1}`}
                            type="number"
                            min="1"
                            step="1"
                            max={draft.durationDays || undefined}
                            value={item.dayNumber}
                            onChange={(event) =>
                              setActivityField(index, 'dayNumber', event.target.value)
                            }
                            required
                          />
                        </FormField>
                        <PlaceFields
                          prefix={`activity-${itemNumber - 1}`}
                          kindLabel="Activity"
                          itemNumber={itemNumber}
                          item={item}
                          onChange={(field, value) => setActivityField(index, field, value)}
                        />
                        <ItemTextFields
                          prefix={`activity-${itemNumber - 1}`}
                          label={`Activity ${itemNumber}`}
                          item={item}
                          onChange={(field, value) => setActivityField(index, field, value)}
                        />
                      </div>
                    )}
                  </div>
                </article>
              )
            })}
          </section>

          <section aria-labelledby="package-days">
            <h2 id="package-days">Day by day</h2>
            <p className="field__hint">
              This is how the traveller sees the package. Write a text for each day; the stays and activities above
              appear on their days, with their time, description and photos.
            </p>
            {Number(draft.durationDays) >= 1 ? (
              <PackageDays
                pkg={previewOf(draft)}
                startDate={draft.departures[0]?.departureDate || null}
                travelers={1}
                preview
                renderDayEditor={(day) => (
                  <div className="pkg-day-editor">
                    <FormField id={`day-title-${day}`} label={`Day ${day} title`} hint="Optional, for example “Old town”.">
                      <Input
                        id={`day-title-${day}`}
                        maxLength={160}
                        value={draft.days[day]?.title ?? ''}
                        onChange={(event) =>
                          setDraft((current) => ({
                            ...current,
                            days: { ...current.days, [day]: { title: event.target.value, body: current.days[day]?.body ?? '' } },
                          }))
                        }
                      />
                    </FormField>
                    <FormField id={`day-body-${day}`} label={`Day ${day} text`} hint="Optional. What the traveller should know about this day.">
                      <Textarea
                        id={`day-body-${day}`}
                        rows={4}
                        maxLength={4000}
                        value={draft.days[day]?.body ?? ''}
                        onChange={(event) =>
                          setDraft((current) => ({
                            ...current,
                            days: { ...current.days, [day]: { title: current.days[day]?.title ?? '', body: event.target.value } },
                          }))
                        }
                      />
                    </FormField>
                  </div>
                )}
              />
            ) : (
              <p className="field__hint">Fill in the number of days above to plan them.</p>
            )}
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
