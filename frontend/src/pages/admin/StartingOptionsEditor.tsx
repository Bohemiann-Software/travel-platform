import { useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import { searchAirports, searchFlights, type Airport, type FlightOffer, type FlightSearchResult } from '../../api/flights'
import type { FlightCost, PackageFlight } from '../../api/packages'
import { Button, FormField, Input } from '../../components'
import { countryName, originCountries } from '../../lib/origin-country'
import { AirportInput } from '../flights/AirportInput'

export interface StartingOptionDraft {
  id: string
  pointId: string
  key?: string
  countryCode: string
  origin: string
  departureDate: string
  capacity: string
  price: string
  doublePrice: string
  flight: PackageFlight | null
  flightCost?: FlightCost | null
  returnFlight?: PackageFlight | null
  returnFlightCost?: FlightCost | null
}

interface EditorProps {
  options: StartingOptionDraft[]
  onChange: (options: StartingOptionDraft[]) => void
}

function flightSearchError(cause: unknown): string {
  if (cause instanceof ApiError) {
    const details = Object.values(cause.fieldErrors)
    return details.length ? details.join(' · ') : cause.message
  }
  return cause instanceof Error ? cause.message : 'Could not search flights.'
}

function pointsOf(options: StartingOptionDraft[]): StartingOptionDraft[] {
  return options.filter((option, index) => options.findIndex((other) => other.pointId === option.pointId) === index)
}

function PointFields({ point, index, options, onChange }: EditorProps & {
  point: StartingOptionDraft
  index: number
}) {
  const [airports, setAirports] = useState<Airport[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    if (!point.countryCode) return
    let active = true
    searchAirports('', 200, point.countryCode).then((result) => {
      if (active) {
        setAirports(result.filter((airport) => airport.countryCode === point.countryCode))
        setLoading(false)
      }
    }).catch((cause: unknown) => {
      if (active) {
        setError(cause instanceof Error ? cause.message : 'Could not load airports.')
        setLoading(false)
      }
    })
    return () => { active = false }
  }, [point.countryCode])

  const changeCountry = (countryCode: string) => {
    setAirports([])
    setError('')
    setLoading(Boolean(countryCode))
    onChange(options.map((option) => option.pointId === point.pointId
      ? { ...option, countryCode, origin: '', flight: null, flightCost: null, returnFlight: null, returnFlightCost: null } : option))
  }
  const changeAirport = (origin: string) => onChange(options.map((option) =>
    option.pointId === point.pointId ? { ...option, origin, flight: null, flightCost: null, returnFlight: null, returnFlightCost: null } : option))

  return (
    <div className="starting-point-fields">
      <FormField id={`point-country-${point.pointId}`} label={`Starting country ${index + 1}`} required>
        <select className="select" id={`point-country-${point.pointId}`} value={point.countryCode} required
          onChange={(event) => changeCountry(event.target.value)}>
          <option value="">Choose a country</option>
          {originCountries([]).map((country) => <option key={country.code} value={country.code}>{country.name}</option>)}
        </select>
      </FormField>
      <FormField id={`point-airport-${point.pointId}`} label={`Starting airport ${index + 1}`} required>
        <select className="select" id={`point-airport-${point.pointId}`} value={point.origin} required
          disabled={!point.countryCode || loading} onChange={(event) => changeAirport(event.target.value)}>
          <option value="">{loading ? 'Loading airports…' : 'Choose an airport'}</option>
          {point.origin && !airports.some((airport) => airport.code === point.origin) ? (
            <option value={point.origin}>{point.origin}</option>
          ) : null}
          {airports.map((airport) => (
            <option key={airport.code} value={airport.code}>{airport.city} · {airport.name} ({airport.code})</option>
          ))}
        </select>
      </FormField>
      <Button variant="ghost" size="sm" onClick={() =>
        onChange(options.filter((option) => option.pointId !== point.pointId))}>
        Remove starting point {index + 1}
      </Button>
      {error ? <p className="field__error starting-point-fields__message" role="alert">{error}</p> : null}
      {!loading && point.countryCode && !airports.length && !error ? (
        <p className="field__hint starting-point-fields__message">No airports are available for this country.</p>
      ) : null}
    </div>
  )
}

export function StartingPointsFields({ options, dates, onChange }: EditorProps & { dates: string[] }) {
  const points = pointsOf(options)
  return (
    <section aria-labelledby="starting-points">
      <div className="filter-panel__header">
        <h3 id="starting-points">Starting points</h3>
        <Button variant="secondary" size="sm" onClick={() => {
          const pointId = crypto.randomUUID()
          onChange([...options, { id: crypto.randomUUID(), pointId, countryCode: '', origin: '',
            departureDate: dates.length === 1 ? dates[0] : '', capacity: '', price: '', doublePrice: '', flight: null }])
        }}>Add starting point</Button>
      </div>
      {points.map((point, index) => (
        <PointFields key={point.pointId} point={point} index={index} options={options} onChange={onChange} />
      ))}
      <p className="field__hint">Choose a country and its departure airport. Each starting flight will use that airport.</p>
    </section>
  )
}

export function StartingFlightEditor({ option, index, onChange }: {
  option: StartingOptionDraft
  index: number
  onChange: (option: StartingOptionDraft) => void
}) {
  const [destination, setDestination] = useState(option.flight?.destination ?? '')
  const [results, setResults] = useState<FlightSearchResult | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const prefix = `starting-flight-${option.id}`

  const search = async () => {
    if (!option.origin || !/^[A-Z]{3}$/.test(destination) || !option.departureDate) {
      setError('Choose a starting airport, arrival airport and departure date.')
      return
    }
    if (option.origin === destination) {
      setError('The starting and arrival airports must be different.')
      return
    }
    setError('')
    setResults(null)
    setLoading(true)
    try {
      setResults(await searchFlights({
        origin: option.origin, destination, departureDate: option.departureDate, adults: 1, children: 0, infants: 0,
        cabinClass: 'ECONOMY', airlines: [], departureTimes: [], sort: 'PRICE_ASC', page: 0, size: 8,
      }))
    } catch (cause) {
      setError(flightSearchError(cause))
    } finally {
      setLoading(false)
    }
  }

  const select = (offer: FlightOffer) => {
    const slice = offer.slices[0]
    if (!slice || !slice.segments.length || slice.originCode !== option.origin || slice.destinationCode !== destination
        || !slice.departingAtLocal?.startsWith(`${option.departureDate}T`)) {
      setError('This result does not match the starting airport, destination and date.')
      return
    }
    onChange({ ...option, flightCost: Number.isFinite(offer.pricePerPassenger) && offer.pricePerPassenger >= 0
      && /^[A-Z]{3}$/.test(offer.currency) ? { source: offer.source, offerId: offer.offerId,
        amount: offer.pricePerPassenger, currency: offer.currency } : null, flight: {
      source: offer.source, offerId: offer.offerId, origin: slice.originCode, destination: slice.destinationCode,
      airline: offer.airlineName,
      flightNumber: slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' / '),
      departureAt: slice.departingAtLocal, arrivalAt: slice.arrivingAtLocal,
      durationMinutes: slice.durationMinutes, stops: slice.stops,
    } })
    setError('')
  }

  return (
    <div className="package-itinerary__item">
      <h3>Starting flight {index + 1}</h3>
      <p>From: {option.origin ? `${countryName(option.countryCode)} · ${option.origin}` : 'Choose a starting point above'}
        {' · '}{option.departureDate || 'Choose a departure date below'}
      </p>
      <FormField id={`${prefix}-destination`} label={`Arrival airport ${index + 1}`} required>
        <AirportInput id={`${prefix}-destination`} value={destination} onChange={(value) => {
          setDestination(value)
          setResults(null)
          setError('')
          onChange({ ...option, flight: null, flightCost: null })
        }} />
      </FormField>
      <Button variant="secondary" onClick={() => void search()} loading={loading}>Search starting flights</Button>
      <p className="field__hint">The selected schedule is saved, but the provider offer is not booked or price-locked.</p>
      {option.flight ? (
        <div className="starting-flight__selected">
          <p role="status">Selected: {option.flight.origin} → {option.flight.destination} · {option.flight.flightNumber} · {option.flight.departureAt}
            {option.flight.source?.toLowerCase() === 'mock' ? ' · Sample flight' : ''}
          </p>
          <Button variant="secondary" size="sm" onClick={() => onChange({ ...option, flight: null, flightCost: null })}>
            Remove selected flight
          </Button>
        </div>
      ) : null}
      {error ? <p role="alert" className="field__error">{error}</p> : null}
      {results?.fallbackData || results?.dataSource?.toLowerCase() === 'mock' ? (
        <p role="status">These are sample flights, not live provider offers.</p>
      ) : null}
      {results ? (
        <ul className="package-itinerary__choices starting-flight__results" aria-label={`Starting flight results ${index + 1}`}>
          {results.content.map((offer) => (
            <li key={`${offer.source}-${offer.offerId}`}>
              <span>
                {offer.airlineName} · {offer.slices[0]?.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' / ') || 'Flight details unavailable'}
                {' · '}{offer.slices[0]?.originCode} → {offer.slices[0]?.destinationCode}
                {' · '}{offer.slices[0]?.departingAtLocal} · {offer.pricePerPassenger} {offer.currency} per person
              </span>
              <Button variant="secondary" size="sm" onClick={() => select(offer)}>Select starting flight</Button>
            </li>
          ))}
          {!results.content.length ? <li>No flights found for this route and date.</li> : null}
        </ul>
      ) : null}
    </div>
  )
}

export function StartingReturnFlightEditor({ option, index, returnDate, onChange }: {
  option: StartingOptionDraft
  index: number
  returnDate: string
  onChange: (option: StartingOptionDraft) => void
}) {
  const [origin, setOrigin] = useState(option.returnFlight?.origin ?? '')
  const [results, setResults] = useState<FlightSearchResult | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const prefix = `return-flight-${option.id}`

  const search = async () => {
    if (!/^[A-Z]{3}$/.test(origin) || !option.origin || !returnDate) {
      setError('Choose a return airport, starting airport, departure date and package duration.')
      return
    }
    if (origin === option.origin) {
      setError(`Return departure airport must differ from the starting airport (${option.origin}). Choose the airport you are flying home from.`)
      return
    }
    setError('')
    setResults(null)
    setLoading(true)
    try {
      setResults(await searchFlights({
        origin, destination: option.origin, departureDate: returnDate, adults: 1, children: 0, infants: 0,
        cabinClass: 'ECONOMY', airlines: [], departureTimes: [], sort: 'PRICE_ASC', page: 0, size: 8,
      }))
    } catch (cause) {
      setError(flightSearchError(cause))
    } finally {
      setLoading(false)
    }
  }

  const select = (offer: FlightOffer) => {
    const slice = offer.slices[0]
    if (!slice || !slice.segments.length || slice.originCode !== origin || slice.destinationCode !== option.origin
        || !slice.departingAtLocal?.startsWith(`${returnDate}T`)) {
      setError('This result does not match the return airport, starting airport and date.')
      return
    }
    onChange({ ...option, returnFlightCost: Number.isFinite(offer.pricePerPassenger) && offer.pricePerPassenger >= 0
      && /^[A-Z]{3}$/.test(offer.currency) ? { source: offer.source, offerId: offer.offerId,
        amount: offer.pricePerPassenger, currency: offer.currency } : null, returnFlight: {
      source: offer.source, offerId: offer.offerId, origin: slice.originCode, destination: slice.destinationCode,
      airline: offer.airlineName,
      flightNumber: slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' / '),
      departureAt: slice.departingAtLocal, arrivalAt: slice.arrivingAtLocal,
      durationMinutes: slice.durationMinutes, stops: slice.stops,
    } })
    setError('')
  }

  return (
    <div className="package-itinerary__item">
      <h3>Return flight {index + 1}</h3>
      <p>To: {option.origin ? `${countryName(option.countryCode)} · ${option.origin}` : 'Choose a starting point above'}
        {' · '}{returnDate || 'Choose a departure date and duration'}
      </p>
      <FormField id={`${prefix}-origin`} label={`Return departure airport ${index + 1}`} required
        hint="Choose the airport you are flying home from, not the starting airport shown above.">
        <AirportInput id={`${prefix}-origin`} value={origin} onChange={(value) => {
          setOrigin(value)
          setResults(null)
          setError('')
          onChange({ ...option, returnFlight: null, returnFlightCost: null })
        }} />
      </FormField>
      <Button variant="secondary" onClick={() => void search()} loading={loading}>Search return flights</Button>
      <p className="field__hint">The selected schedule is saved, but the provider offer is not booked or price-locked.</p>
      {option.returnFlight ? (
        <div className="starting-flight__selected">
          <p role="status">Selected: {option.returnFlight.origin} → {option.returnFlight.destination} · {option.returnFlight.flightNumber} · {option.returnFlight.departureAt}
            {option.returnFlight.source?.toLowerCase() === 'mock' ? ' · Sample flight' : ''}
          </p>
          <Button variant="secondary" size="sm" onClick={() => onChange({ ...option, returnFlight: null, returnFlightCost: null })}>
            Remove selected return flight
          </Button>
        </div>
      ) : null}
      {error ? <p role="alert" className="field__error">{error}</p> : null}
      {results?.fallbackData || results?.dataSource?.toLowerCase() === 'mock' ? (
        <p role="status">These are sample flights, not live provider offers.</p>
      ) : null}
      {results ? (
        <ul className="package-itinerary__choices starting-flight__results" aria-label={`Return flight results ${index + 1}`}>
          {results.content.map((offer) => (
            <li key={`${offer.source}-${offer.offerId}`}>
              <span>{offer.airlineName} · {offer.slices[0]?.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' / ') || 'Flight details unavailable'}
                {' · '}{offer.slices[0]?.originCode} → {offer.slices[0]?.destinationCode}
                {' · '}{offer.slices[0]?.departingAtLocal} · {offer.pricePerPassenger} {offer.currency} per person
              </span>
              <Button variant="secondary" size="sm" onClick={() => select(offer)}>Select return flight</Button>
            </li>
          ))}
          {!results.content.length ? <li>No flights found for this route and date.</li> : null}
        </ul>
      ) : null}
    </div>
  )
}


export function StartingCapacitiesEditor({ options, dates, currency, onChange }: EditorProps & {
  dates: string[]
  currency: string
}) {
  if (!options.length) return null
  return (
    <div>
      <h3>Starting point prices and capacity</h3>
      <p className="field__hint">Set the date, package price and capacity separately for each starting flight.</p>
      {options.map((option, index) => (
        <div className="search-bar__fields" key={option.id}>
          <p>{option.origin ? `${countryName(option.countryCode)} · ${option.origin}` : `Starting point ${index + 1}`}</p>
          <FormField id={`point-date-${option.id}`} label={`Starting departure date ${index + 1}`} required>
            <select id={`point-date-${option.id}`} value={option.departureDate} required onChange={(event) =>
              onChange(options.map((item) => item.id === option.id
                ? { ...item, departureDate: event.target.value, flight: null, flightCost: null, returnFlight: null, returnFlightCost: null } : item))}>
              <option value="">Choose a departure</option>
              {dates.map((date) => <option key={date} value={date}>{date}</option>)}
            </select>
          </FormField>
          <FormField id={`point-price-${option.id}`} label={`Single adult total ${index + 1} (${currency})`} required>
            <Input id={`point-price-${option.id}`} type="number" min="0.01" step="0.01" required value={option.price}
              onChange={(event) => onChange(options.map((item) =>
                item.id === option.id ? { ...item, price: event.target.value } : item))} />
          </FormField>
          <FormField id={`point-double-price-${option.id}`} label={`Two adults total ${index + 1} (${currency})`} required>
            <Input id={`point-double-price-${option.id}`} type="number" min="0.01" step="0.01" required value={option.doublePrice}
              onChange={(event) => onChange(options.map((item) =>
                item.id === option.id ? { ...item, doublePrice: event.target.value } : item))} />
          </FormField>
          <FormField id={`point-capacity-${option.id}`} label={`Maximum travelers ${index + 1}`} required>
            <Input id={`point-capacity-${option.id}`} type="number" min="1" step="1" required value={option.capacity}
              onChange={(event) => onChange(options.map((item) =>
                item.id === option.id ? { ...item, capacity: event.target.value } : item))} />
          </FormField>
          {options.filter((item) => item.pointId === option.pointId).length > 1 ? (
            <Button variant="ghost" size="sm" onClick={() => onChange(options.filter((item) => item.id !== option.id))}>
              Remove starting departure {index + 1}
            </Button>
          ) : null}
        </div>
      ))}
      {dates.length > 1 ? pointsOf(options).map((point, index) => (
        <Button key={point.pointId} variant="secondary" size="sm" onClick={() => onChange([...options, {
          id: crypto.randomUUID(), pointId: point.pointId, countryCode: point.countryCode, origin: point.origin,
          departureDate: '', capacity: '', price: '', doublePrice: '', flight: null,
        }])}>Add date for starting point {index + 1}</Button>
      )) : null}
      <p className="field__hint">
        Packages with future legacy bookings cannot switch to starting points.
        A starting flight with future bookings cannot be changed or removed.
      </p>
    </div>
  )
}
