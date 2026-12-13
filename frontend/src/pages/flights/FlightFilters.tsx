import { Button, FilterPanel, FormField, Input } from '../../components'
import {
  DEPARTURE_TIME_LABELS,
  type DepartureTime,
  type FlightFacets,
  type FlightSearchQuery,
} from '../../api/flights'
import { money } from './flight-format'

const TIME_ORDER: DepartureTime[] = ['MORNING', 'AFTERNOON', 'EVENING', 'NIGHT']

const STOP_OPTIONS: { value: number | undefined; label: string; count: (f: FlightFacets) => number }[] = [
  { value: undefined, label: 'Any number of stops', count: (f) => f.directCount + f.oneStopCount + f.twoOrMoreStopsCount },
  { value: 0, label: 'Direct only', count: (f) => f.directCount },
  { value: 1, label: 'Up to 1 stop', count: (f) => f.directCount + f.oneStopCount },
]

/**
 * Filters of the flight search (FR-08), grouped as in design screen 03:
 * stops, departure time, price, airlines and baggage. The page owns the query
 * and writes it into the URL, so nothing is stored here. Counts come from the
 * backend facets, which are computed before the filters are applied.
 */
export function FlightFilters({
  query,
  facets,
  currency,
  onChange,
  onClear,
}: {
  query: FlightSearchQuery
  facets: FlightFacets | null
  currency: string
  onChange: (patch: Partial<FlightSearchQuery>) => void
  onClear: () => void
}) {
  const toggleTime = (value: DepartureTime) =>
    onChange({
      departureTimes: query.departureTimes.includes(value)
        ? query.departureTimes.filter((item) => item !== value)
        : [...query.departureTimes, value],
    })

  const toggleAirline = (code: string) =>
    onChange({
      airlines: query.airlines.includes(code)
        ? query.airlines.filter((item) => item !== code)
        : [...query.airlines, code],
    })

  return (
    <FilterPanel onClear={onClear}>
      <fieldset className="choice-group">
        <legend className="field__label">Stops</legend>
        {STOP_OPTIONS.map((option) => (
          <label className="choice" key={option.label}>
            <input
              type="radio"
              name="flight-stops"
              checked={query.maxStops === option.value}
              onChange={() => onChange({ maxStops: option.value })}
            />
            <span>{option.label}</span>
            {facets ? (
              <span className="field__hint" style={{ marginLeft: 'auto' }}>
                {option.count(facets)}
              </span>
            ) : null}
          </label>
        ))}
      </fieldset>

      <fieldset className="choice-group">
        <legend className="field__label">Departure time</legend>
        {TIME_ORDER
          .map((value) => (
            <label className="choice" key={value}>
              <input
                type="checkbox"
                checked={query.departureTimes.includes(value)}
                onChange={() => toggleTime(value)}
              />
              <span>{DEPARTURE_TIME_LABELS[value]}</span>
            </label>
          ))}
      </fieldset>

      <FormField
        id="filter-flight-max-price"
        label={`Price per passenger, up to (${currency})`}
        hint={facets?.minPrice != null && facets.maxPrice != null ? `Fares run from ${money(facets.minPrice, currency)} to ${money(facets.maxPrice, currency)}.` : undefined}
      >
        <Input
          id="filter-flight-max-price"
          type="number"
          min={0}
          inputMode="decimal"
          value={query.maxPrice ?? ''}
          onChange={(event) =>
            onChange({ maxPrice: event.target.value === '' ? undefined : Number(event.target.value) })
          }
        />
      </FormField>

      {facets && facets.airlines.length > 0 ? (
        <fieldset className="choice-group">
          <legend className="field__label">Airlines</legend>
          {facets.airlines.map((airline) => (
            <label className="choice" key={airline.code}>
              <input
                type="checkbox"
                checked={query.airlines.includes(airline.code)}
                onChange={() => toggleAirline(airline.code)}
              />
              <span>{airline.name}</span>
              <span className="field__hint" style={{ marginLeft: 'auto' }}>
                from {money(airline.cheapestPricePerPassenger, currency)}
              </span>
            </label>
          ))}
        </fieldset>
      ) : null}

      <label className="choice">
        <input
          type="checkbox"
          checked={query.checkedBagIncluded === true}
          onChange={(event) => onChange({ checkedBagIncluded: event.target.checked ? true : undefined })}
        />
        <span>Checked bag included</span>
      </label>

      <Button variant="ghost" size="sm" onClick={onClear} block>
        Clear all filters
      </Button>
    </FilterPanel>
  )
}
