import { useState } from 'react'
import { searchFlights, type FlightOffer, type FlightSearchResult } from '../../api/flights'
import type { PackageFlight } from '../../api/packages'
import { Button, FormField, Input } from '../../components'
import { AirportInput } from '../flights/AirportInput'

export interface StartingOptionDraft {
  id: string
  key?: string
  departureDate: string
  capacity: string
  price: string
  flight: PackageFlight | null
}

function OptionEditor({
  option, index, dates, currency, onChange, onRemove,
}: {
  option: StartingOptionDraft
  index: number
  dates: string[]
  currency: string
  onChange: (option: StartingOptionDraft) => void
  onRemove: () => void
}) {
  const [origin, setOrigin] = useState(option.flight?.origin ?? '')
  const [destination, setDestination] = useState(option.flight?.destination ?? '')
  const [results, setResults] = useState<FlightSearchResult | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const prefix = `starting-option-${index}`

  const search = async () => {
    if (!/^[A-Z]{3}$/.test(origin) || !/^[A-Z]{3}$/.test(destination) || !option.departureDate) {
      setError('Choose both airports and a departure date.')
      return
    }
    setError('')
    setResults(null)
    setLoading(true)
    try {
      const found = await searchFlights({
        origin, destination, departureDate: option.departureDate, adults: 1, children: 0, infants: 0,
        cabinClass: 'ECONOMY', airlines: [], departureTimes: [], sort: 'PRICE_ASC', page: 0, size: 8,
      })
      setResults(found)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not search flights.')
    } finally {
      setLoading(false)
    }
  }

  const select = (offer: FlightOffer) => {
    const slice = offer.slices[0]
    if (!slice || !slice.segments.length || slice.originCode !== origin || slice.destinationCode !== destination
        || !slice.departingAtLocal?.startsWith(`${option.departureDate}T`)) {
      setError('This result does not match the requested airports and date.')
      return
    }
    onChange({ ...option, flight: {
      source: offer.source, offerId: offer.offerId, origin: slice.originCode, destination: slice.destinationCode,
      airline: offer.airlineName,
      flightNumber: slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' / '),
      departureAt: slice.departingAtLocal, arrivalAt: slice.arrivingAtLocal,
      durationMinutes: slice.durationMinutes, stops: slice.stops,
    } })
    setError('')
  }

  const changeRoute = (update: () => void) => {
    update()
    setResults(null)
    onChange({ ...option, flight: null })
  }

  return (
    <div className="booking-rail">
      <h3>Starting point {index + 1}</h3>
      <div className="search-bar__fields">
        <FormField id={`${prefix}-date`} label="Departure date" required>
          <select id={`${prefix}-date`} value={option.departureDate} required onChange={(event) => {
            setResults(null)
            onChange({ ...option, departureDate: event.target.value, flight: null })
          }}>
            <option value="">Choose a departure</option>
            {dates.map((date) => <option key={date} value={date}>{date}</option>)}
          </select>
        </FormField>
        <FormField id={`${prefix}-origin`} label="Starting airport" required>
          <AirportInput id={`${prefix}-origin`} value={origin}
            onChange={(value) => changeRoute(() => setOrigin(value))} />
        </FormField>
        <FormField id={`${prefix}-destination`} label="Arrival airport" required>
          <AirportInput id={`${prefix}-destination`} value={destination}
            onChange={(value) => changeRoute(() => setDestination(value))} />
        </FormField>
        <FormField id={`${prefix}-price`} label={`Package price per person (${currency})`} required>
          <Input id={`${prefix}-price`} type="number" min="0.01" step="0.01" required value={option.price}
            onChange={(event) => onChange({ ...option, price: event.target.value })} />
        </FormField>
        <FormField id={`${prefix}-capacity`} label="Maximum travellers" required>
          <Input id={`${prefix}-capacity`} type="number" min="1" step="1" required value={option.capacity}
            onChange={(event) => onChange({ ...option, capacity: event.target.value })} />
        </FormField>
      </div>
      <Button variant="secondary" onClick={() => void search()} loading={loading}>Search starting flights</Button>{' '}
      <Button variant="ghost" onClick={onRemove}>Remove starting point {index + 1}</Button>
      <p className="field__hint">The selected schedule is saved, but the provider offer is not booked or price-locked.</p>
      {option.flight ? <p role="status">Selected: {option.flight.origin} → {option.flight.destination} · {option.flight.flightNumber} · {option.flight.departureAt}
        {option.flight.source?.toLowerCase() === 'mock' ? ' · Sample flight' : ''}
      </p> : null}
      {error ? <p role="alert" className="field__error">{error}</p> : null}
      {results?.fallbackData || results?.dataSource?.toLowerCase() === 'mock' ? (
        <p role="status">These are sample flights, not live provider offers.</p>
      ) : null}
      {results ? (
        <ul aria-label={`Starting flight results ${index + 1}`}>
          {results.content.map((offer) => (
            <li key={`${offer.source}-${offer.offerId}`}>
              {offer.airlineName} · {offer.slices[0]?.originCode} → {offer.slices[0]?.destinationCode}
              {' · '}{offer.slices[0]?.departingAtLocal} · {offer.pricePerPassenger} {offer.currency}{' '}
              <Button variant="ghost" size="sm" onClick={() => select(offer)}>Select starting flight</Button>
            </li>
          ))}
          {!results.content.length ? <li>No flights found for this route and date.</li> : null}
        </ul>
      ) : null}
    </div>
  )
}

export function StartingOptionsEditor({
  options, dates, currency, onChange,
}: {
  options: StartingOptionDraft[]
  dates: string[]
  currency: string
  onChange: (options: StartingOptionDraft[]) => void
}) {
  return (
    <section aria-labelledby="starting-options">
      <div className="filter-panel__header">
        <h2 id="starting-options">Starting points</h2>
        <Button variant="secondary" size="sm" onClick={() => onChange([...options, {
          id: crypto.randomUUID(), departureDate: '', capacity: '', price: '', flight: null,
        }])}>Add starting point</Button>
      </div>
      <p className="field__hint">
        Add a flight, price and capacity for each starting airport and departure date.
        These flights precede the shared itinerary; do not add them again there.
        The package discount applies to each starting price.
      </p>
      <p className="field__hint">
        Packages with future legacy bookings cannot switch to starting points.
        A starting flight with future bookings cannot be changed or removed.
      </p>
      {options.map((option, index) => (
        <OptionEditor key={option.id} option={option} index={index} dates={dates} currency={currency}
          onChange={(next) => onChange(options.map((item) => item.id === option.id ? next : item))}
          onRemove={() => onChange(options.filter((item) => item.id !== option.id))} />
      ))}
    </section>
  )
}
