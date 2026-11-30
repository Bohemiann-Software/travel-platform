import { Button, FilterPanel, FormField, Input, Select } from '../../components'
import { AMENITY_CODES, AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, type BoardType, type HotelSearchQuery, type HotelSummary } from '../../api/hotels'

const RATING_OPTIONS = [
  { value: '', label: 'Any rating' },
  { value: '4', label: '4 and above' },
  { value: '3', label: '3 and above' },
  { value: '2', label: '2 and above' },
]

const BOARD_OPTIONS = [
  { value: '', label: 'Any' },
  ...(['ROOM_ONLY', 'BREAKFAST', 'HALF_BOARD', 'FULL_BOARD', 'ALL_INCLUSIVE'] as BoardType[]).map(
    (value) => ({ value, label: BOARD_TYPE_LABELS[value] }),
  ),
]

/**
 * Counts next to each option, as the design flow shows them ("4 stars 11").
 * They are counted over the stays currently loaded, so the label says so and
 * nobody reads them as "everything the provider has".
 */
function countStars(hotels: HotelSummary[], stars: number): number {
  return hotels.filter((hotel) => hotel.stars === stars).length
}

function countAmenity(hotels: HotelSummary[], code: string): number {
  return hotels.filter((hotel) => (hotel.amenities ?? []).includes(code)).length
}

function countRefundable(hotels: HotelSummary[]): number {
  return hotels.filter((hotel) => hotel.offer?.refundable).length
}

/**
 * Filters of the hotel search (FR-13), grouped as in the design flow: stars,
 * what the stay includes, then price and rating.
 *
 * Every change is reported upwards immediately; the page owns the query and
 * writes it into the URL, so the filters hold no state of their own.
 */
export function HotelFilters({
  query,
  currency,
  hotels,
  onChange,
  onClear,
}: {
  query: HotelSearchQuery
  currency: string
  hotels: HotelSummary[]
  onChange: (patch: Partial<HotelSearchQuery>) => void
  onClear: () => void
}) {
  const selectedStars = query.stars ?? []
  const selectedAmenities = (query.amenities ?? []) as string[]

  const toggleStar = (value: number) =>
    onChange({
      stars: selectedStars.includes(value)
        ? selectedStars.filter((star) => star !== value)
        : [...selectedStars, value],
    })

  const toggleAmenity = (code: string) =>
    onChange({
      amenities: selectedAmenities.includes(code)
        ? selectedAmenities.filter((item) => item !== code)
        : [...selectedAmenities, code],
    })

  return (
    <FilterPanel onClear={onClear}>
      <fieldset className="choice-group">
        <legend className="field__label">Stars</legend>
        {[5, 4, 3, 2, 1].map((value) => (
          <label className="choice" key={value}>
            <input
              type="checkbox"
              checked={selectedStars.includes(value)}
              onChange={() => toggleStar(value)}
            />
            <span>
              {value} star{value === 1 ? '' : 's'}
            </span>
            <span className="field__hint" style={{ marginLeft: 'auto' }}>
              {countStars(hotels, value)}
            </span>
          </label>
        ))}
      </fieldset>

      <fieldset className="choice-group">
        <legend className="field__label">Includes</legend>
        {AMENITY_CODES.map((code) => (
          <label className="choice" key={code}>
            <input
              type="checkbox"
              checked={selectedAmenities.includes(code)}
              onChange={() => toggleAmenity(code)}
            />
            <span>{AMENITY_LABELS[code]}</span>
            <span className="field__hint" style={{ marginLeft: 'auto' }}>
              {countAmenity(hotels, code)}
            </span>
          </label>
        ))}
        <p className="field__hint">
          Counted over the {hotels.length} stays on this page. Choosing several means a stay must
          have all of them. {countRefundable(hotels)} of them allow free cancellation.
        </p>
      </fieldset>

      <FormField id="filter-board" label="Board">
        <Select
          id="filter-board"
          options={BOARD_OPTIONS}
          value={query.boardType ?? ''}
          onChange={(event) =>
            onChange({
              boardType: event.target.value === '' ? undefined : (event.target.value as BoardType),
            })
          }
        />
      </FormField>

      <FormField id="filter-min-price" label={`Price per night, from (${currency})`}>
        <Input
          id="filter-min-price"
          type="number"
          min={0}
          inputMode="decimal"
          value={query.minPrice ?? ''}
          onChange={(event) =>
            onChange({ minPrice: event.target.value === '' ? undefined : Number(event.target.value) })
          }
        />
      </FormField>

      <FormField id="filter-max-price" label={`Price per night, up to (${currency})`}>
        <Input
          id="filter-max-price"
          type="number"
          min={0}
          inputMode="decimal"
          value={query.maxPrice ?? ''}
          onChange={(event) =>
            onChange({ maxPrice: event.target.value === '' ? undefined : Number(event.target.value) })
          }
        />
      </FormField>

      <FormField
        id="filter-min-rating"
        label="Guest rating"
        hint="Our own reviews when we have them, otherwise the provider score."
      >
        <Select
          id="filter-min-rating"
          options={RATING_OPTIONS}
          value={query.minRating === undefined ? '' : String(query.minRating)}
          onChange={(event) =>
            onChange({ minRating: event.target.value === '' ? undefined : Number(event.target.value) })
          }
        />
      </FormField>

      <Button variant="ghost" size="sm" onClick={onClear} block>
        Clear all filters
      </Button>
    </FilterPanel>
  )
}
