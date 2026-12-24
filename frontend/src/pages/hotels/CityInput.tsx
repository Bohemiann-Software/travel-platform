import { useEffect, useId, useState } from 'react'
import { searchCities, type Place } from '../../api/geocoding'
import { Input } from '../../components'
import { useSuggestionList } from '../../hooks/useSuggestionList'

/**
 * The city of a stay, with towns suggested as it is typed. Picking one also fixes the country, which the hotel
 * provider needs. The suggestions are a convenience: typing a name and searching works without them.
 */
export function CityInput({
  id,
  value,
  placeholder,
  onType,
  onPick,
}: {
  id: string
  value: string
  placeholder?: string
  onType: (city: string) => void
  onPick: (city: string, countryCode: string) => void
}) {
  const listId = useId()
  const [found, setFound] = useState<{ text: string; places: Place[] }>({ text: '', places: [] })
  const places = found.text === value.trim() ? found.places : []
  const list = useSuggestionList(places.length, (index) => onPick(places[index].name, places[index].countryCode))
  const { open } = list

  useEffect(() => {
    const text = value.trim()
    // only while someone is typing: a city filled in from the address bar needs no list
    if (!open || text.length < 2) return
    let cancelled = false
    searchCities(text).then((answer) => {
      if (!cancelled) setFound({ text, places: answer })
    })
    return () => {
      cancelled = true
    }
  }, [value, open])

  return (
    <div className="airport-field">
      <Input
        id={id}
        value={value}
        placeholder={placeholder}
        autoComplete="off"
        role="combobox"
        aria-expanded={list.listed}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={list.active >= 0 ? `${listId}-${list.active}` : undefined}
        onChange={(event) => {
          onType(event.target.value)
          list.show()
        }}
        onBlur={list.hide}
        onKeyDown={list.onKeyDown}
        required
      />
      {list.listed ? (
        <ul className="airport-field__list" id={listId} role="listbox">
          {places.map((place, index) => (
            <li key={place.key} id={`${listId}-${index}`} className="airport-field__option" {...list.optionProps(index)}>
              <strong>{place.name}</strong>
              <span>{place.region && place.region !== place.name ? `${place.region}, ${place.country}` : place.country}</span>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  )
}
