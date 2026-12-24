import { useState, type FormEvent } from 'react'
import { ApiError } from '../api/client'
import { getPreferenceCities, savePreferences, type TravelPreferences } from '../api/preferences'
import { AMENITY_CODES, AMENITY_LABELS, TRAVEL_STYLES, type AmenityCode, type TravelStyle } from '../api/types'
import { Button, CheckboxGroup, ErrorMessage, FormField, Input, Select, useToast } from '../components'
import { useAsync } from '../hooks/useAsync'

const budgets = ['Budget', 'Economy', 'Mid-range', 'Upscale', 'Luxury'].map((name, index) => ({
  value: String(index + 1),
  label: `${index + 1} · ${name}`,
}))
const styles = TRAVEL_STYLES.map(value => ({
  value,
  label: value.charAt(0) + value.slice(1).toLowerCase(),
}))
const amenities = AMENITY_CODES.map(value => ({ value, label: AMENITY_LABELS[value] }))
const empty: TravelPreferences = {
  budgetLevel: null, travelStyle: null, preferredCities: [], preferredAmenities: [],
}

function addCity(cities: string[], input: string) {
  const city = input.trim()
  if (!city || cities.some(item => item.localeCompare(city, 'en', { sensitivity: 'base' }) === 0)) return cities
  return [...cities, city]
}

export function TravelPreferencesForm({ initial, onSaved }: { initial: TravelPreferences; onSaved?: () => void }) {
  const { showToast } = useToast()
  const [draft, setDraft] = useState(initial)
  const [city, setCity] = useState('')
  // only suggestions: the backend checks the cities when the form is saved
  const known = useAsync(getPreferenceCities, [])
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  function update(changes: Partial<TravelPreferences>) {
    setDraft(current => ({ ...current, ...changes }))
    setError(null)
  }

  function commitCity() {
    update({ preferredCities: addCity(draft.preferredCities, city) })
    setCity('')
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) return
    setSaving(true)
    setError(null)
    try {
      const saved = await savePreferences({
        ...draft,
        preferredCities: addCity(draft.preferredCities, city),
      })
      setDraft(saved)
      setCity('')
      showToast('Travel preferences saved.', 'success')
      onSaved?.()
    } catch (cause) {
      setError(cause instanceof ApiError ? cause.message : 'Could not save your preferences. Please try again.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="travel-prefs" onSubmit={save} aria-label="Travel preferences">
      <p className="travel-prefs__intro">Choose as many or as few preferences as you like.</p>
      <fieldset className="travel-prefs__fields" disabled={saving}>
        <div className="travel-prefs__pair">
          <FormField id="travel-budget" label="Budget level">
            <Select
              id="travel-budget"
              options={budgets}
              placeholder="No preference"
              value={draft.budgetLevel ?? ''}
              onChange={event => update({ budgetLevel: Number(event.target.value) || null })}
            />
          </FormField>
          <FormField id="travel-style" label="Travel style">
            <Select
              id="travel-style"
              options={styles}
              placeholder="No preference"
              value={draft.travelStyle ?? ''}
              onChange={event => update({ travelStyle: (event.target.value || null) as TravelStyle | null })}
            />
          </FormField>
        </div>
        <FormField id="preferred-cities" label="Preferred cities">
          <div className="travel-prefs__entry">
            <Input
              id="preferred-cities"
              placeholder="Enter a city"
              list="known-cities"
              autoComplete="off"
              maxLength={100}
              value={city}
              onChange={event => setCity(event.target.value)}
              onKeyDown={event => {
                if (event.key === 'Enter' && !event.nativeEvent.isComposing) {
                  event.preventDefault()
                  commitCity()
                }
              }}
            />
            <datalist id="known-cities">
              {(known.data ?? []).map(name => <option key={name} value={name} />)}
            </datalist>
            <Button variant="secondary" onClick={commitCity} disabled={!city.trim()}>Add</Button>
          </div>
          {draft.preferredCities.length > 0 && (
            <div className="travel-prefs__cities">
              {draft.preferredCities.map(name => (
                <Button
                  key={name}
                  size="sm"
                  variant="ghost"
                  aria-label={`Remove ${name}`}
                  onClick={() => update({ preferredCities: draft.preferredCities.filter(item => item !== name) })}
                >
                  <span>{name}</span><span aria-hidden="true">×</span>
                </Button>
              ))}
            </div>
          )}
        </FormField>
        <CheckboxGroup
          legend="Preferred amenities"
          options={amenities}
          value={draft.preferredAmenities}
          onChange={codes => update({ preferredAmenities: codes as AmenityCode[] })}
        />
        {error && <ErrorMessage message={error} />}
        <div className="travel-prefs__actions">
          <Button
            variant="ghost"
            onClick={() => {
              update(empty)
              setCity('')
            }}
          >
            Clear all
          </Button>
          <Button variant="accent" type="submit" loading={saving}>Save preferences</Button>
        </div>
      </fieldset>
    </form>
  )
}
