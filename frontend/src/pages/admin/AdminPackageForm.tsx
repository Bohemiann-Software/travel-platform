import { useState } from 'react'
import { adminApi } from '../../api/admin'
import { ApiError } from '../../api/client'
import { RouteMap } from '../../components/map/RouteMap'
import { PictureUpload } from './PictureUpload'
import {
  Button,
  DateInput,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  NumberStepper,
  PageHeader,
  Pagination,
  Skeleton,
  Textarea,
  useToast,
} from '../../components'
import {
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
  getPackageComponentCosts,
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
  PackageComponentCosts,
  FlightCost,
  HotelQuote,
} from '../../api/packages'
import { useAsync } from '../../hooks/useAsync'
import { AirportInput } from '../flights/AirportInput'
import { PackageDays } from '../packages/PackageDays'
import { defaultStay } from '../hotels/hotel-search-params'
import { countryOfCity } from '../flights/airport-coordinates'
import { assetUrl } from '../../lib/assets'
import {
  StartingCapacitiesEditor, StartingFlightEditor, StartingReturnFlightEditor, StartingPointsFields, type StartingOptionDraft,
} from './StartingOptionsEditor'
import { countryName } from '../../lib/origin-country'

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
  searchCheckIn: string
  searchCheckOut: string
  searchAdults: string
  searchRooms: string
  nights: string
  latitude: string
  longitude: string
  startTime: string
  description: string
  /** One address on each line. */
  photoUrls: string
  singleQuote: HotelQuote | null
  doubleQuote: HotelQuote | null
  singleHotelName: string
  doubleHotelName: string
}

interface ActivityDraft {
  activityId: string
  original: { name: string; city: string; durationMinutes: string; price: string; currency: string } | null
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
  cost: FlightCost | null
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
  coverImageUrl: string
  durationDays: string
  pricePerPerson: string
  doublePriceTotal: string
  currency: string
  featured: boolean
  discountPercent: string
  departures: DepartureDraft[]
  startingOptions: StartingOptionDraft[]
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
  fallbackData?: boolean
  totalPages?: number
}

interface FlightSearchState {
  loading: boolean
  error: string | null
  results: FlightSearchResult | null
}

function packageToDraft(packageItem: PackageResponse | null, costs: PackageComponentCosts | null): PackageDraft {
  const startingPointIds = new Map<string, string>()
  const flightCost = (flight: PackageFlight | null | undefined) => costs?.flights.find(
    (cost) => cost.source === flight?.source && cost.offerId === flight?.offerId,
  ) ?? null
  return {
    title: packageItem?.title ?? '',
    destination: packageItem?.destination ?? '',
    description: packageItem?.description ?? '',
    coverImageUrl: packageItem?.coverImageUrl ?? '',
    durationDays: packageItem?.durationDays.toString() ?? '',
    // the form holds the price before the discount; the response gives the one after it
    pricePerPerson: (packageItem?.originalPricePerPerson ?? packageItem?.pricePerPerson)?.toString() ?? '',
    doublePriceTotal: packageItem ? String(packageItem.originalDoublePriceTotal
      ?? (packageItem.originalPricePerPerson ?? packageItem.pricePerPerson) * 2) : '',
    featured: packageItem?.featured ?? false,
    discountPercent: packageItem?.discountPercent?.toString() ?? '',
    currency: packageItem?.currency ?? 'EUR',
    departures: (packageItem?.departures ?? [{ departureDate: '', capacity: '' }]).map((departure) => ({
      departureDate: departure.departureDate,
      capacity: departure.capacity.toString(),
    })),
    startingOptions: (packageItem?.startingOptions ?? []).map((option) => {
      const origin = option.flight.origin ?? ''
      let pointId = startingPointIds.get(origin)
      if (!pointId) {
        pointId = crypto.randomUUID()
        startingPointIds.set(origin, pointId)
      }
      return {
        id: crypto.randomUUID(), pointId, countryCode: option.countryCode ?? '', origin,
        key: option.key, departureDate: option.departureDate, capacity: String(option.capacity),
        price: String(option.originalPricePerPerson ?? option.pricePerPerson),
        doublePrice: String(option.originalDoublePriceTotal ?? (option.originalPricePerPerson ?? option.pricePerPerson) * 2),
        flight: option.flight,
        flightCost: flightCost(option.flight),
        returnFlight: option.returnFlight ?? null,
        returnFlightCost: flightCost(option.returnFlight),
      }
    }),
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
              cost: flightCost(entry.flight),
            }
          }
          if (entry.kind === 'hotel') {
            const hotelCost = costs?.hotels.find((cost) => cost.hotelId === entry.hotel.hotelId)
            const savedQuote = hotelCost?.single ?? hotelCost?.doubleOccupancy
            return {
              kind: entry.kind,
              hotelId: entry.hotel.hotelId.toString(),
              hotelName: entry.hotel.name ?? '',
              hotelCity: '',
              searchCity: packageItem.destination,
              searchCheckIn: savedQuote?.checkIn ?? packageItem.departures?.[0]?.departureDate ?? defaultStay().checkIn,
              searchCheckOut: savedQuote?.checkOut ?? addDays(packageItem.departures?.[0]?.departureDate ?? defaultStay().checkIn, entry.hotel.nights),
              searchAdults: '2',
              searchRooms: String(savedQuote?.rooms ?? 1),
              nights: entry.hotel.nights.toString(),
              latitude: entry.hotel.latitude?.toString() ?? '',
              longitude: entry.hotel.longitude?.toString() ?? '',
              startTime: entry.hotel.startTime?.slice(0, 5) ?? '',
              description: entry.hotel.description ?? '',
              photoUrls: (entry.hotel.photoUrls ?? []).join('\n'),
              singleQuote: hotelCost?.single ?? null,
              doubleQuote: hotelCost?.doubleOccupancy ?? null,
              singleHotelName: hotelCost?.single ? entry.hotel.name ?? '' : '',
              doubleHotelName: hotelCost?.doubleOccupancy ? entry.hotel.name ?? '' : '',
            }
          }
          const activity = entry.activity
          const original = {
            name: activity.name ?? '',
            city: activity.city ?? '',
            durationMinutes: activity.durationMinutes?.toString() ?? '',
            price: activity.price?.toString() ?? '',
            currency: activity.currency ?? packageItem.currency,
          }
          return {
            kind: entry.kind,
            activityId: activity.activityId.toString(),
            original,
            city: original.city,
            durationMinutes: original.durationMinutes,
            price: original.price,
            dayNumber: entry.activity.dayNumber.toString(),
            latitude: entry.activity.latitude?.toString() ?? '',
            longitude: entry.activity.longitude?.toString() ?? '',
            startTime: entry.activity.startTime?.slice(0, 5) ?? '',
            description: entry.activity.description ?? '',
            photoUrls: (entry.activity.photoUrls ?? []).join('\n'),
            name: original.name,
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
  for (const [index, item] of draft.items.entries()) {
    if (item.kind === 'hotel') names.set(`h${item.hotelId}`, item.hotelName)
    if (item.kind === 'activity') names.set(`a${activityNeedsCreation(item) ? -(index + 1) : item.activityId}`, item.name)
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

function activityNeedsCreation(item: ActivityDraft): boolean {
  return !item.original || (['name', 'city', 'durationMinutes', 'price'] as const)
    .some((field) => item[field] !== item.original?.[field])
}

/** The id of the activity of a row: the saved one, the one just created, or a preview stand-in. */
function activityIdOf(item: ActivityDraft, index: number, created: Map<number, number>): number {
  if (!activityNeedsCreation(item)) return Number(item.activityId)
  return created.get(index) ?? -(index + 1)
}

function componentCostDetails(draft: PackageDraft, option: StartingOptionDraft | null, adults: 1 | 2): {
  text: string
  lines: string[]
} {
  const amounts = new Map<string, number>()
  const lines: string[] = []
  let missing = false
  const add = (label: string, amount: number | null | undefined, currency: string | null | undefined, multiplier = 1) => {
    if (amount == null || !Number.isFinite(amount) || !currency) {
      missing = true
      return
    }
    const cents = Math.round(amount * 100) * multiplier
    amounts.set(currency, (amounts.get(currency) ?? 0) + cents)
    lines.push(`${label}: ${currency} ${(cents / 100).toFixed(2)}`)
  }
  if (option) {
    const days = Number(draft.durationDays)
    const returnDate = option.departureDate && Number.isInteger(days) && days > 0
      ? addDays(option.departureDate, days - 1) : ''
    const departureValid = option.flight?.origin === option.origin
      && option.flight.departureAt?.startsWith(`${option.departureDate}T`)
    const returnValid = option.returnFlight?.destination === option.origin
      && option.returnFlight.departureAt?.startsWith(`${returnDate}T`)
    add(`Starting flight ${option.origin} → ${option.flight?.destination ?? ''}`,
      departureValid ? option.flightCost?.amount : null, option.flightCost?.currency, adults)
    add(`Return flight ${option.returnFlight?.origin ?? ''} → ${option.origin}`,
      returnValid ? option.returnFlightCost?.amount : null, option.returnFlightCost?.currency, adults)
  }
  for (const item of draft.items) {
    if (item.kind === 'flight') {
      add(`Itinerary flight ${item.origin || '?'} → ${item.destination || '?'}`,
        item.cost?.amount, item.cost?.currency, adults)
    } else if (item.kind === 'hotel') {
      const quote = adults === 1 ? item.singleQuote : item.doubleQuote
      if (quote && hotelQuoteMatches(item, quote)) {
        const name = adults === 1 ? item.singleHotelName : item.doubleHotelName
        add(`Hotel ${name || item.hotelName || `#${item.hotelId}`} (${adults} adult${adults === 2 ? 's' : ''})`,
          quote.amount, quote.currency)
      } else {
        missing = true
      }
    } else {
      add(`Activity ${item.name || `#${item.activityId}`}`,
        item.price.trim() ? Number(item.price) : null, item.original?.currency ?? draft.currency, adults)
    }
  }
  const text = [...amounts.entries()].map(([currency, cents]) => `${currency} ${(cents / 100).toFixed(2)}`).join(' + ')
  return {
    text: missing ? `${text ? `${text} · ` : ''}Incomplete: select all flight and hotel prices`
      : text || 'No priced items selected',
    lines,
  }
}

function hotelQuoteMatches(item: HotelDraft, quote: HotelQuote): boolean {
  return quote.checkIn === item.searchCheckIn && quote.checkOut === item.searchCheckOut
    && quote.rooms === Number(item.searchRooms)
}

function hotelSearchMatches(item: HotelDraft, query: HotelSearchQuery): boolean {
  return item.searchCity.trim() === query.city && item.searchCheckIn === query.checkIn
    && item.searchCheckOut === query.checkOut && Number(item.searchAdults) === query.adults
    && Number(item.searchRooms) === query.rooms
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
    capacity: draft.startingOptions.length
      ? draft.startingOptions.filter((option) => option.departureDate === departure.departureDate)
        .reduce((sum, option) => sum + (Number(option.capacity) || 0), 0)
      : Number(departure.capacity),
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
  const costs: PackageComponentCosts = {
    flights: [
      ...draft.items.flatMap((item) => item.kind === 'flight' && item.cost && item.offerId === item.cost.offerId
        && item.source === item.cost.source ? [item.cost] : []),
      ...draft.startingOptions.flatMap((option) => [
        option.flight && option.flightCost?.offerId === option.flight.offerId && option.flightCost?.source === option.flight.source ? option.flightCost : null,
        option.returnFlight && option.returnFlightCost?.offerId === option.returnFlight.offerId && option.returnFlightCost?.source === option.returnFlight.source ? option.returnFlightCost : null,
      ].filter((cost): cost is FlightCost => cost != null)),
    ],
    hotels: draft.items.flatMap((item) => item.kind === 'hotel' && item.hotelId
      ? [{ hotelId: Number(item.hotelId),
          single: item.singleQuote && hotelQuoteMatches(item, item.singleQuote) ? item.singleQuote : null,
          doubleOccupancy: item.doubleQuote && hotelQuoteMatches(item, item.doubleQuote) ? item.doubleQuote : null }] : []),
  }

  return {
    title: draft.title.trim(),
    destination: draft.destination.trim(),
    description: optionalText(draft.description),
    coverImageUrl: optionalText(draft.coverImageUrl),
    durationDays: Number(draft.durationDays),
    pricePerPerson: draft.startingOptions.length
      ? Math.min(...draft.startingOptions.map((option) => Number(option.price)))
      : Number(draft.pricePerPerson),
    doublePriceTotal: draft.startingOptions.length ? null : Number(draft.doublePriceTotal),
    componentCosts: costs,
    currency: draft.currency,
    flightOrigin: flights[0]?.origin ?? null,
    flightDestination: flights[0]?.destination ?? null,
    airline: flights[0]?.airline ?? null,
    flights,
    departures,
    startingOptions: draft.startingOptions.map((option) => ({
      key: option.key,
      departureDate: option.departureDate,
      capacity: Number(option.capacity),
      pricePerPerson: Number(option.price),
      doublePriceTotal: Number(option.doublePrice),
      flight: option.flight ?? {},
      returnFlight: option.returnFlight ?? null,
    })),
    hotels,
    activities,
    days: dayTexts.length > 0 ? dayTexts : undefined,
    featured: draft.featured || undefined,
    discountPercent: draft.discountPercent.trim() ? Number(draft.discountPercent) : undefined,
  }
}

export function AdminPackageForm({ packageId, onCancel, onSaved }: AdminPackageFormProps) {
  const packageDetails = useAsync(
    async () => {
      if (packageId === null) return null
      const [item, costs] = await Promise.all([getPackageById(packageId), getPackageComponentCosts(packageId)])
      return { item, costs }
    },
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
      initialPackage={packageDetails.data?.item ?? null}
      initialCosts={packageDetails.data?.costs ?? null}
      onCancel={onCancel}
      onSaved={onSaved}
    />
  )
}

function PackageEditor({
  packageId,
  initialPackage,
  initialCosts,
  onCancel,
  onSaved,
}: {
  packageId: number | null
  initialPackage: PackageResponse | null
  initialCosts: PackageComponentCosts | null
  onCancel: () => void
  onSaved: () => void
}) {
  const [draft, setDraft] = useState(() => packageToDraft(initialPackage, initialCosts))
  const [startingFlightIds, setStartingFlightIds] = useState(() =>
    draft.startingOptions.filter((option) => option.flight).map((option) => option.id))
  const [returnFlightIds, setReturnFlightIds] = useState(() =>
    draft.startingOptions.filter((option) => option.returnFlight).map((option) => option.id))
  const [choosingFlight, setChoosingFlight] = useState(false)
  const [flightChoice, setFlightChoice] = useState('')
  const [saving, setSaving] = useState(false)
  const [uploadingCover, setUploadingCover] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const [hotelSearches, setHotelSearches] = useState<Record<number, HotelSearchState>>({})
  const [flightSearches, setFlightSearches] = useState<Record<number, FlightSearchState>>({})
  const { showToast } = useToast()
  const isEditing = packageId !== null

  const setField = (
    field: keyof Omit<PackageDraft, 'departures' | 'startingOptions' | 'items' | 'days' | 'featured'>,
    value: string,
  ) => {
    if (field === 'destination') {
      setHotelSearches({})
      setDraft((current) => ({
        ...current,
        destination: value,
        items: current.items.map((item) =>
          item.kind === 'hotel' && item.searchCity === current.destination
            ? { ...item, searchCity: value, singleQuote: null, doubleQuote: null, singleHotelName: '', doubleHotelName: '' }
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
              cost: null,
            }
          : item,
      ),
    }))
  }

  const setHotelField = (index: number, field: keyof HotelDraft, value: string) => {
    if (['hotelId', 'searchCity', 'searchCheckIn', 'searchCheckOut', 'searchAdults', 'searchRooms', 'nights'].includes(field)) {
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
      items: current.items.map((item, row) => {
        if (row !== index || item.kind !== 'hotel') return item
        const next = { ...item, [field]: value }
        if (['hotelId', 'searchCity', 'searchCheckIn', 'searchCheckOut', 'searchRooms', 'nights'].includes(field)) {
          next.singleQuote = null
          next.doubleQuote = null
          next.singleHotelName = ''
          next.doubleHotelName = ''
        }
        if (field === 'searchCheckOut') {
          const days = (Date.parse(`${value}T00:00:00Z`) - Date.parse(`${item.searchCheckIn}T00:00:00Z`)) / 86400000
          next.nights = Number.isSafeInteger(days) && days > 0 ? String(days) : ''
        } else if (field === 'searchCheckIn' || field === 'nights') {
          const nights = Number(next.nights)
          const checkout = new Date(Date.parse(`${next.searchCheckIn}T00:00:00Z`) + nights * 86400000)
          next.searchCheckOut = next.searchCheckIn && Number.isSafeInteger(nights) && nights > 0 && nights <= 32767
            && !Number.isNaN(checkout.valueOf()) && checkout.getUTCFullYear() <= 9999
            ? checkout.toISOString().slice(0, 10) : ''
        }
        return next
      }),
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
              cost: null,
            }
          : kind === 'hotel'
            ? {
                kind,
                hotelId: '',
                hotelName: '',
                hotelCity: '',
                searchCity: current.destination,
                searchCheckIn: current.departures.find((departure) => departure.departureDate > localToday())?.departureDate ?? defaultStay().checkIn,
                searchCheckOut: addDays(current.departures.find((departure) => departure.departureDate > localToday())?.departureDate ?? defaultStay().checkIn, 2),
                searchAdults: '2',
                searchRooms: '1',
                nights: '2',
                latitude: '',
                longitude: '',
                startTime: '',
                description: '',
                photoUrls: '',
                singleQuote: null,
                doubleQuote: null,
                singleHotelName: '',
                doubleHotelName: '',
              }
            : {
                kind,
                activityId: '',
                original: null,
                city: current.destination,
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

  const searchHotelOccupancy = (index: number, item: HotelDraft, adults: 1 | 2) => {
    const next = { ...item, searchAdults: String(adults) }
    setDraft((current) => ({
      ...current,
      items: current.items.map((existing, row) =>
        row === index && existing.kind === 'hotel' ? { ...existing, searchAdults: String(adults) } : existing),
    }))
    setHotelSearches((current) => ({
      ...current,
      [index]: { loading: false, selectingId: null, error: null, query: null, results: [] },
    }))
    void searchHotelForItem(index, next)
  }

  const searchHotelForItem = async (index: number, item: HotelDraft, page = 0) => {
    const departureDate = item.searchCheckIn
    const nights = Number(item.nights)
    const invalidStay = 'Enter a hotel city and a check-out date after check-in.'
    const error = !item.searchCity.trim() || !departureDate
      || (item.searchCheckOut !== '' && item.searchCheckOut <= departureDate)
      ? invalidStay
      : !Number.isSafeInteger(nights) || nights < 1 || nights > 32767
        ? 'Enter a whole number of nights between 1 and 32767.'
        : !item.searchCheckOut ? invalidStay : null
    if (error) {
      setHotelSearches((current) => ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error,
          query: null,
          results: [],
        },
      }))
      return
    }

    const query: HotelSearchQuery = {
      city: item.searchCity.trim(),
      countryCode: countryOfCity(item.searchCity) ?? undefined,
      checkIn: departureDate,
      checkOut: item.searchCheckOut,
      adults: Number(item.searchAdults),
      rooms: Number(item.searchRooms),
      currency: draft.currency,
      sort: 'PRICE_ASC',
      page,
      size: 10,
    }
    setHotelSearches((current) => ({
      ...current,
      [index]: { loading: true, selectingId: null, error: null, query, results: [] },
    }))
    try {
      const response = await searchHotels(query)
      setHotelSearches((current) => current[index]?.query !== query ? current : ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: null,
          query,
          results: response.content,
          fallbackData: response.fallbackData,
          totalPages: response.totalPages,
        },
      }))
    } catch (error) {
      const details = error instanceof ApiError ? Object.values(error.fieldErrors) : []
      setHotelSearches((current) => current[index]?.query !== query ? current : ({
        ...current,
        [index]: {
          loading: false,
          selectingId: null,
          error: details.length ? details.join(' · ')
            : error instanceof Error ? error.message : 'Could not search hotels.',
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
      const quote: HotelQuote | null = hotel.offer && Number.isFinite(hotel.offer.totalAmount)
        && hotel.offer.totalAmount >= 0 && /^[A-Z]{3}$/.test(hotel.offer.currency) ? {
        amount: hotel.offer.totalAmount, currency: hotel.offer.currency, checkIn: search.query.checkIn,
        checkOut: search.query.checkOut, rooms: search.query.rooms,
      } : null
      setDraft((current) => ({
        ...current,
        items: current.items.map((item, row) => {
          if (row !== index || item.kind !== 'hotel' || !search.query || !hotelSearchMatches(item, search.query)) return item
          const sameHotel = item.hotelId === String(selected.hotelId)
          return {
            ...item, hotelId: String(selected.hotelId), hotelName: selected.name, hotelCity: selected.city ?? '',
            singleQuote: search.query?.adults === 1 ? quote : sameHotel ? item.singleQuote : null,
            doubleQuote: search.query?.adults === 2 ? quote : sameHotel ? item.doubleQuote : null,
            singleHotelName: search.query?.adults === 1 ? selected.name : sameHotel ? item.singleHotelName : '',
            doubleHotelName: search.query?.adults === 2 ? selected.name : sameHotel ? item.doubleHotelName : '',
          }
        }),
      }))
      setHotelSearches((current) => current[index]?.query !== search.query ? current : ({
        ...current,
        [index]: { ...search, selectingId: null, error: null },
      }))
    } catch (error) {
      setHotelSearches((current) => current[index]?.query !== search.query ? current : ({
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
              cost: Number.isFinite(offer.pricePerPassenger) && offer.pricePerPassenger >= 0
                && /^[A-Z]{3}$/.test(offer.currency) ? { source: offer.source, offerId: offer.offerId,
                  amount: offer.pricePerPassenger, currency: offer.currency } : null,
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
    setDraft((current) => {
      const previousDate = current.departures[index]?.departureDate
      return {
        ...current,
        departures: current.departures.map((departure, row) =>
          row === index ? { ...departure, [field]: value } : departure,
        ),
        startingOptions: field === 'departureDate'
          ? current.startingOptions.map((option) => option.departureDate === previousDate
            ? { ...option, departureDate: value, flight: null, flightCost: null, returnFlight: null, returnFlightCost: null } : option)
          : current.startingOptions,
      }
    })
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (uploadingCover) return
    setFormError(null)
    if (draft.coverImageUrl.trim() && photoProblem(draft.coverImageUrl)) {
      setFormError(photoProblem(draft.coverImageUrl))
      return
    }
    if (draft.items.some((item) => item.kind === 'hotel' && !item.hotelId)) {
      setFormError('Select each hotel from the search results.')
      return
    }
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
    if (draft.startingOptions.length) {
      if (draft.startingOptions.some((option) => !option.countryCode || !option.origin || !option.flight?.offerId
          || option.flight.origin !== option.origin
          || !option.departureDate || !Number.isInteger(Number(option.capacity)) || Number(option.capacity) < 1
          || !Number.isFinite(Number(option.price)) || Number(option.price) <= 0
          || !Number.isFinite(Number(option.doublePrice)) || Number(option.doublePrice) <= 0
          || !draft.departures.some((departure) => departure.departureDate === option.departureDate))) {
        setFormError('Choose a flight, price, capacity and valid departure date for every starting point.')
        return
      }
      if (draft.startingOptions.some((option) => {
        const flight = option.returnFlight
        if (!flight) return !isEditing
        const date = addDays(option.departureDate, durationDays - 1)
        return !flight.offerId || flight.destination !== option.origin || !flight.departureAt?.startsWith(`${date}T`)
      })) {
        setFormError('Choose a return flight to the starting airport on the last day for every new package.')
        return
      }
      if (draft.departures.some((departure) =>
        !draft.startingOptions.some((option) => option.departureDate === departure.departureDate))) {
        setFormError('Add at least one starting point for every departure date.')
        return
      }
    }

    setSaving(true)
    try {
      // an activity written in this form is added to the catalogue first, then the package uses its id
      const created = new Map<number, number>()
      for (const [index, item] of draft.items.entries()) {
        if (item.kind === 'activity' && activityNeedsCreation(item)) {
          const saved = await adminApi.createActivity({
            name: item.name.trim(),
            city: item.city.trim(),
            description: optionalText(item.description),
            durationMinutes: Number(item.durationMinutes),
            price: Number(item.price || 0),
            currency: item.original?.currency ?? draft.currency,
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

      <form className="hotel-detail package-form" onSubmit={submit}>
        <div className="hotel-detail__main">
          <section aria-labelledby="package-details">
            <h2 id="package-details">Details</h2>
            <div className="package-form__details">
              <div className="package-form__row">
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
              </div>
              <div>
                <StartingPointsFields options={draft.startingOptions}
                  dates={draft.departures.map((departure) => departure.departureDate).filter(Boolean)}
                  onChange={(startingOptions) => setDraft((current) => ({ ...current, startingOptions }))} />
              </div>
              <div className="package-form__row package-form__row--numbers">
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
              {!draft.startingOptions.length ? <FormField
                id="package-price"
                label={`Single adult total (${draft.currency})`}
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
              </FormField> : null}
              {!draft.startingOptions.length ? <FormField
               id="package-double-price" label={`Two adults total (${draft.currency})`} required>
               <Input id="package-double-price" type="number" min="0.01" step="0.01"
                 value={draft.doublePriceTotal} onChange={(event) => setField('doublePriceTotal', event.target.value)} required />
              </FormField> : null}
              </div>
              <FormField
                id="package-discount"
                label="Discount (%)"
                hint="Optional, 1 to 90. The discount applies to each starting price."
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
                {!draft.startingOptions.length && Number(draft.pricePerPerson) > 0 && Number(draft.discountPercent) >= 1 && Number(draft.discountPercent) <= 90 ? (
                  <span className="field__hint">
                    One adult pays {draft.currency} {(Number(draft.pricePerPerson) * (100 - Number(draft.discountPercent)) / 100).toFixed(2)}.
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
                  value={draft.description}
                  onChange={(event) => setField('description', event.target.value)}
                  rows={4}
                />
              </FormField>
              <FormField id="package-cover" label="Package picture" hint="Upload a picture or enter an image URL.">
                <Input
                  id="package-cover"
                  value={draft.coverImageUrl}
                  onChange={(event) => setField('coverImageUrl', event.target.value)}
                  placeholder="https://..."
                  maxLength={500}
                />
                <PictureUpload label="Upload package picture" onUploaded={(url) => setField('coverImageUrl', url)} onBusyChange={setUploadingCover} />
                {draft.coverImageUrl ? (
                  <>
                    <img className="package-cover-preview" src={assetUrl(draft.coverImageUrl)} alt="Package picture preview" />
                    <Button variant="secondary" size="sm" onClick={() => setField('coverImageUrl', '')}>Remove picture</Button>
                  </>
                ) : null}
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
                <Button variant="secondary" size="sm" onClick={() => {
                  if (draft.startingOptions.length) {
                    setFlightChoice('')
                    setChoosingFlight(true)
                  } else {
                    addItineraryItem('flight')
                  }
                }}>
                  Add flight
                </Button>
              </div>
            </div>
            <p className="field__hint">
              Add hotels, activities and flights in the order they should appear to travelers.
              Use the arrows to change the order.
            </p>
            {choosingFlight ? (
              <div className="package-form__row">
                <FormField id="flight-type" label="Flight type" required>
                  <select className="select" id="flight-type" value={flightChoice} onChange={(event) => setFlightChoice(event.target.value)}>
                    <option value="">Choose a flight</option>
                    <option value="itinerary">Itinerary flight</option>
                    {draft.startingOptions.filter((option) => !startingFlightIds.includes(option.id)).map((option) => (
                      <option key={option.id} value={`starting:${option.id}`}>
                        Starting point: {option.origin ? `${countryName(option.countryCode)} · ${option.origin}` : 'Choose an airport above'}
                        {' · '}{option.departureDate || 'Choose a departure date below'}
                      </option>
                    ))}
                    {draft.startingOptions.filter((option) => !returnFlightIds.includes(option.id)).map((option) => (
                      <option key={`return-${option.id}`} value={`return:${option.id}`}>
                        Return to starting point: {option.origin ? `${countryName(option.countryCode)} · ${option.origin}` : 'Choose an airport above'}
                        {' · '}{option.departureDate || 'Choose a departure date below'}
                      </option>
                    ))}
                  </select>
                </FormField>
                <Button variant="secondary" size="sm" disabled={!flightChoice} onClick={() => {
                  if (flightChoice === 'itinerary') {
                    addItineraryItem('flight')
                  } else {
                    const [kind, id] = flightChoice.split(':')
                    if (draft.startingOptions.some((option) => option.id === id)) {
                      if (kind === 'starting' && !startingFlightIds.includes(id)) {
                        setStartingFlightIds((ids) => [...ids, id])
                      } else if (kind === 'return' && !returnFlightIds.includes(id)) {
                        setReturnFlightIds((ids) => [...ids, id])
                      }
                    }
                  }
                  setChoosingFlight(false)
                  setFlightChoice('')
                }}>Continue</Button>
                <Button variant="ghost" size="sm" onClick={() => setChoosingFlight(false)}>Cancel</Button>
              </div>
            ) : null}
            {draft.startingOptions.map((option, index) => startingFlightIds.includes(option.id) || returnFlightIds.includes(option.id) ? (
              <div key={option.id}>
                {startingFlightIds.includes(option.id) ? <><StartingFlightEditor key={`${option.id}-${option.origin}-${option.departureDate}`}
                  option={option} index={index} onChange={(next) => setDraft((current) => ({
                    ...current, startingOptions: current.startingOptions.map((item) => item.id === option.id ? next : item),
                  }))} />
                  <Button variant="ghost" size="sm" onClick={() => {
                    setStartingFlightIds((ids) => ids.filter((id) => id !== option.id))
                    setDraft((current) => ({ ...current, startingOptions: current.startingOptions.map((item) =>
                      item.id === option.id ? { ...item, flight: null, flightCost: null } : item) }))
                  }}>Remove starting flight {index + 1}</Button></> : null}
                {returnFlightIds.includes(option.id) ? (
                  <>
                  <StartingReturnFlightEditor
                    key={`${option.id}-${option.origin}-${option.departureDate}-${draft.durationDays}`}
                    option={option} index={index}
                    returnDate={option.departureDate && Number.isInteger(Number(draft.durationDays)) && Number(draft.durationDays) > 0
                      ? addDays(option.departureDate, Number(draft.durationDays) - 1) : ''}
                    onChange={(next) => setDraft((current) => ({
                      ...current, startingOptions: current.startingOptions.map((item) => item.id === option.id ? next : item),
                    }))} />
                  <Button variant="ghost" size="sm" onClick={() => {
                    setReturnFlightIds((ids) => ids.filter((id) => id !== option.id))
                    setDraft((current) => ({ ...current, startingOptions: current.startingOptions.map((item) =>
                      item.id === option.id ? { ...item, returnFlight: null, returnFlightCost: null } : item) }))
                  }}>Remove return flight {index + 1}</Button>
                  </>
                ) : null}
              </div>
            ) : null)}
            {draft.items.length === 0 && !draft.startingOptions.some((option) => startingFlightIds.includes(option.id) || returnFlightIds.includes(option.id)) ? (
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
                  <div className="package-form__row">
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
                          <DateInput
                            id={`flight-date-${itemNumber - 1}`}
                            min={localToday()}
                            value={item.searchDate}
                            onChange={(value) =>
                              setFlightSearchField(index, 'searchDate', value)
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
                                    {` · ${offer.pricePerPassenger} ${offer.currency} per person`}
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
                            required
                          >
                            <Input
                              id={`hotel-city-${itemNumber - 1}`}
                              value={item.searchCity}
                              required
                              onChange={(event) =>
                                setHotelField(index, 'searchCity', event.target.value)
                              }
                            />
                          </FormField>
                          <FormField
                            id={`hotel-nights-${itemNumber - 1}`}
                            label={`Nights ${itemNumber}`}
                            hint="Changing nights updates check-out; changing check-out updates nights."
                            required
                          >
                            <Input
                              id={`hotel-nights-${itemNumber - 1}`}
                              type="number"
                              min="1"
                              max="32767"
                              step="1"
                              value={item.nights}
                              required
                              onChange={(event) => setHotelField(index, 'nights', event.target.value)}
                            />
                          </FormField>
                        </div>
                        <div className="package-itinerary__search-details">
                          <FormField id={`hotel-checkin-${itemNumber}`} label={`Check-in ${itemNumber}`} required>
                            <DateInput
                              id={`hotel-checkin-${itemNumber}`}
                              value={item.searchCheckIn}
                              onChange={(value) => setHotelField(index, 'searchCheckIn', value)}
                              required
                            />
                          </FormField>
                          <FormField id={`hotel-checkout-${itemNumber}`} label={`Check-out ${itemNumber}`} required>
                            <DateInput
                              id={`hotel-checkout-${itemNumber}`}
                              value={item.searchCheckOut}
                              min={item.searchCheckIn}
                              onChange={(value) => setHotelField(index, 'searchCheckOut', value)}
                              required
                            />
                          </FormField>
                          <NumberStepper
                            label={`Adults ${itemNumber}`}
                            value={Number(item.searchAdults)}
                            min={1}
                            max={2}
                            onChange={(value) => setHotelField(index, 'searchAdults', String(value))}
                          />
                          <NumberStepper
                            label={`Rooms ${itemNumber}`}
                            value={Number(item.searchRooms)}
                            min={1}
                            max={5}
                            onChange={(value) => setHotelField(index, 'searchRooms', String(value))}
                          />
                        </div>
                        <p className="field__hint">
                          Set Adults to 1, search and select a hotel. Then set Adults to 2, search again and select the same hotel.
                          {' '}1 adult: {item.singleQuote ? `${item.singleQuote.amount} ${item.singleQuote.currency}` : 'not selected'}.
                          {' '}2 adults: {item.doubleQuote ? `${item.doubleQuote.amount} ${item.doubleQuote.currency}` : 'not selected'}.
                        </p>
                        {item.singleQuote ? (
                          <p className="field__hint" role="status">
                            1 adult hotel selected: {item.singleHotelName || item.hotelName || `Hotel #${item.hotelId}`} · {item.singleQuote.amount} {item.singleQuote.currency}
                          </p>
                        ) : null}
                        {item.doubleQuote ? (
                          <p className="field__hint" role="status">
                            2 adult hotel selected: {item.doubleHotelName || item.hotelName || `Hotel #${item.hotelId}`} · {item.doubleQuote.amount} {item.doubleQuote.currency}
                          </p>
                        ) : null}
                        <div className="form-field">
                          <span className="field__label">Find a hotel</span>
                          <div className="admin-actions">
                            <Button
                              type="button"
                              variant="secondary"
                              onClick={() => void searchHotelForItem(index, item)}
                              disabled={hotelSearches[index]?.loading || Boolean(hotelSearches[index]?.selectingId)}
                            >
                              {hotelSearches[index]?.loading ? 'Searching…' : 'Search hotels'}
                            </Button>
                            <Button
                              type="button"
                              variant="secondary"
                              onClick={() => searchHotelOccupancy(index, item, 1)}
                              disabled={hotelSearches[index]?.loading || Boolean(hotelSearches[index]?.selectingId)}
                            >
                              Search for 1 adult
                            </Button>
                            <Button
                              type="button"
                              variant="secondary"
                              onClick={() => searchHotelOccupancy(index, item, 2)}
                              disabled={hotelSearches[index]?.loading || Boolean(hotelSearches[index]?.selectingId)}
                            >
                              Search for 2 adults
                            </Button>
                          </div>
                          <span className="field__hint">
                            Search by city, dates and guests to select a hotel.
                          </span>
                        </div>
                        {hotelSearches[index]?.error ? (
                          <p className="field__hint" role="alert">{hotelSearches[index].error}</p>
                        ) : null}
                        {hotelSearches[index]?.fallbackData ? (
                          <p className="field__hint" role="status">The provider is unavailable; these sample results are not live availability.</p>
                        ) : null}
                        {hotelSearches[index]?.results.length ? (
                          <>
                            <ul className="package-itinerary__choices" aria-label={`Hotel search results ${itemNumber}`}>
                              {hotelSearches[index].results.map((hotel) => (
                                <li key={`${hotel.source}-${hotel.externalId}`}>
                                  <span>
                                    {hotel.name} · {hotel.city || 'Location unavailable'}
                                    {hotel.stars ? ` · ${hotel.stars} stars` : ''}
                                    {hotel.offer && Number.isFinite(hotel.offer.totalAmount)
                                      ? ` · ${hotel.offer.totalAmount} ${hotel.offer.currency} total · ${hotel.offer.nightlyAmount} ${hotel.offer.currency} per night`
                                      : ' · Price unavailable'}
                                  </span>
                                  <Button
                                    type="button"
                                    variant="ghost"
                                    size="sm"
                                    disabled={Boolean(hotelSearches[index].selectingId)}
                                    onClick={() => void selectHotelResult(index, hotel)}
                                  >
                                    {hotelSearches[index].selectingId === hotel.externalId
                                      ? 'Saving…'
                                      : hotel.hotelId ? 'Select hotel' : 'Add and select'}
                                  </Button>
                                </li>
                              ))}
                            </ul>
                            <Pagination
                              page={(hotelSearches[index].query?.page ?? 0) + 1}
                              pageCount={hotelSearches[index].totalPages ?? 0}
                              onChange={(page) => void searchHotelForItem(index, item, page - 1)}
                            />
                          </>
                        ) : hotelSearches[index]?.query && !hotelSearches[index].loading && !hotelSearches[index].error ? (
                          <p className="field__hint">No hotels found for this stay.</p>
                        ) : null}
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
                      </>
                    ) : (
                      <div className="package-itinerary__paired-fields">
                        <FormField id={`activity-name-${itemNumber - 1}`} label={`Activity name ${itemNumber}`} required={activityNeedsCreation(item)}>
                          <Input
                            id={`activity-name-${itemNumber - 1}`}
                            maxLength={150}
                            value={item.name}
                            onChange={(event) => setActivityField(index, 'name', event.target.value)}
                            required={activityNeedsCreation(item)}
                          />
                        </FormField>
                        <FormField id={`activity-city-${itemNumber - 1}`} label={`Activity city ${itemNumber}`} required={activityNeedsCreation(item)}>
                          <Input
                            id={`activity-city-${itemNumber - 1}`}
                            value={item.city}
                            onChange={(event) => setActivityField(index, 'city', event.target.value)}
                            required={activityNeedsCreation(item)}
                          />
                        </FormField>
                        <FormField id={`activity-duration-${itemNumber - 1}`} label={`Duration in minutes ${itemNumber}`} required={activityNeedsCreation(item)}>
                          <Input
                            id={`activity-duration-${itemNumber - 1}`}
                            type="number"
                            min="1"
                            step="1"
                            value={item.durationMinutes}
                            onChange={(event) => setActivityField(index, 'durationMinutes', event.target.value)}
                            required={activityNeedsCreation(item)}
                          />
                        </FormField>
                        <FormField id={`activity-price-${itemNumber - 1}`} label={`Price of the activity ${itemNumber}`} hint={`In ${item.original?.currency ?? draft.currency}. Use 0 when it is in the package price.`}>
                          <Input
                            id={`activity-price-${itemNumber - 1}`}
                            type="number"
                            min="0"
                            step="0.01"
                            value={item.price}
                            onChange={(event) => setActivityField(index, 'price', event.target.value)}
                          />
                        </FormField>
                        {item.original ? <p className="field__hint">
                          Changing these details creates a separate activity without changing other packages.
                        </p> : null}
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
            </div>
            {draft.departures.map((departure, index) => (
              <div className="package-form__row" key={`departure-${index}`}>
                <FormField
                  id={`departure-date-${index}`}
                  label={`Departure date ${index + 1}`}
                  required
                >
                  <DateInput
                    id={`departure-date-${index}`}
                    min={localTomorrow()}
                    value={departure.departureDate}
                    onChange={(value) =>
                      setDepartureField(index, 'departureDate', value)
                    }
                    required
                  />
                </FormField>
                {!draft.startingOptions.length ? <FormField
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
                </FormField> : null}
                {draft.departures.length > 1 ? <Button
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
                </Button> : null}
              </div>
            ))}
            <StartingCapacitiesEditor options={draft.startingOptions}
              dates={draft.departures.map((departure) => departure.departureDate).filter(Boolean)}
              currency={draft.currency}
              onChange={(startingOptions) => setDraft((current) => ({ ...current, startingOptions }))} />
          </section>
          <section aria-labelledby="component-costs">
            <h2 id="component-costs">Estimated component costs</h2>
            <p className="field__hint">
              Saved provider quotes are estimates, not reservations or locked prices. Different currencies are not converted.
              Activities and flights are priced per adult; hotel quotes are totals for the selected rooms and dates.
              Set the package selling prices separately.
            </p>
            {(draft.startingOptions.length ? draft.startingOptions : [null]).map((option) => (
              <div key={option?.id ?? 'package'}>
                {option ? <h3>{option.origin || 'Starting point'} · {option.departureDate || 'Choose a date'}</h3> : null}
                {([1, 2] as const).map((adults) => {
                  const details = componentCostDetails(draft, option, adults)
                  return (
                    <div key={adults}>
                      <p>{adults} adult{adults === 2 ? 's' : ''} total: {details.text}</p>
                      {details.lines.length ? (
                        <ul>
                          {details.lines.map((line) => <li key={line}>{line}</li>)}
                        </ul>
                      ) : null}
                    </div>
                  )
                })}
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
            <Button variant="accent" block type="submit" loading={saving} disabled={uploadingCover}>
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
