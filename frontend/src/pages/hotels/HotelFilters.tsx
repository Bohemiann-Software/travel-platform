import {
  Button,
  CheckboxGroup,
  FilterPanel,
  FormField,
  Input,
  RadioGroup,
  Select,
} from '../../components'
import { AMENITY_CODES, AMENITY_LABELS } from '../../api/types'
import { BOARD_TYPE_LABELS, type BoardType, type HotelSearchQuery } from '../../api/hotels'

const STAR_OPTIONS = [5, 4, 3, 2, 1].map((value) => ({
  value: String(value),
  label: `${value} star${value === 1 ? '' : 's'}`,
}))

const AMENITY_OPTIONS = AMENITY_CODES.map((code) => ({
  value: code,
  label: AMENITY_LABELS[code],
}))

const BOARD_OPTIONS = [
  { value: '', label: 'Any' },
  ...(['ROOM_ONLY', 'BREAKFAST', 'HALF_BOARD', 'FULL_BOARD', 'ALL_INCLUSIVE'] as BoardType[]).map(
    (value) => ({ value, label: BOARD_TYPE_LABELS[value] }),
  ),
]

const RATING_OPTIONS = [
  { value: '', label: 'Any rating' },
  { value: '4', label: '4 and above' },
  { value: '3', label: '3 and above' },
  { value: '2', label: '2 and above' },
]

/**
 * Filters of the hotel search (FR-13).
 *
 * Every change is reported upwards immediately; the page owns the query and
 * writes it into the URL, so the filters themselves hold no state.
 */
export function HotelFilters({
  query,
  currency,
  onChange,
  onClear,
}: {
  query: HotelSearchQuery
  currency: string
  onChange: (patch: Partial<HotelSearchQuery>) => void
  onClear: () => void
}) {
  return (
    <FilterPanel onClear={onClear}>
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

      <CheckboxGroup
        legend="Stars"
        options={STAR_OPTIONS}
        value={(query.stars ?? []).map(String)}
        onChange={(next) => onChange({ stars: next.map(Number) })}
      />

      <CheckboxGroup
        legend="Amenities"
        options={AMENITY_OPTIONS}
        value={(query.amenities ?? []) as string[]}
        onChange={(next) => onChange({ amenities: next })}
      />

      <RadioGroup
        legend="Board type"
        name="boardType"
        options={BOARD_OPTIONS}
        value={query.boardType ?? ''}
        onChange={(next) => onChange({ boardType: next === '' ? undefined : (next as BoardType) })}
      />

      <p className="field__hint" style={{ marginTop: 'var(--space-3)' }}>
        Selecting several amenities means a hotel must have all of them.
      </p>

      <Button variant="ghost" size="sm" onClick={onClear} block>
        Clear all filters
      </Button>
    </FilterPanel>
  )
}
