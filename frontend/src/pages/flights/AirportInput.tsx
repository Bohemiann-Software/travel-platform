import { useEffect, useId, useState } from 'react'
import { Input } from '../../components'
import { searchAirports, type Airport } from '../../api/flights'
import { useSuggestionList } from '../../hooks/useSuggestionList'

const asValue = (text: string) => (text.length <= 3 ? text.toUpperCase() : text)

/**
 * An airport field: a three letter code typed by hand, or a city or airport name. Suggestions come from
 * `/flights/airports`; leaving the field with a name in it takes the code of the best suggestion. A failed
 * suggestion request is ignored, so typing the code always works.
 */
export function AirportInput({
  id,
  value,
  placeholder,
  onChange,
  required = true,
}: {
  id: string
  value: string
  placeholder?: string
  onChange: (code: string) => void
  required?: boolean
}) {
  const listId = useId()
  const [found, setFound] = useState<{ text: string; airports: Airport[] }>({ text: '', airports: [] })

  // the box shows what was typed; the form gets the code in capitals. A value set from outside replaces the box.
  const [typed, setTyped] = useState(value)
  const [seen, setSeen] = useState(value)
  if (seen !== value) {
    setSeen(value)
    if (value !== asValue(typed)) setTyped(value)
  }

  // only what answers the text now in the box; a late or older answer is not offered
  const options = found.text === value.trim() ? found.airports : []
  const list = useSuggestionList(options.length, (index) => {
    setTyped(options[index].code)
    onChange(options[index].code)
  })

  useEffect(() => {
    const text = value.trim()
    if (text.length < 2) return
    let cancelled = false
    searchAirports(text)
      .then((airports) => {
        if (!cancelled && Array.isArray(airports)) setFound({ text, airports })
      })
      .catch(() => {
        /* suggestions are optional */
      })
    return () => {
      cancelled = true
    }
  }, [value])

  /** Turns a typed name into a code. Three letters are left alone: that is a code typed by hand. */
  const takeBest = () => {
    if (value.trim().length <= 3) {
      setTyped(value)
      return
    }
    if (options[0]) onChange(options[0].code)
  }

  return (
    <div className="airport-field">
      <Input
        id={id}
        value={typed}
        placeholder={placeholder}
        maxLength={40}
        autoComplete="off"
        role="combobox"
        aria-expanded={list.listed}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={list.active >= 0 ? `${listId}-${list.active}` : undefined}
        onChange={(event) => {
          setTyped(event.target.value)
          onChange(asValue(event.target.value))
          list.show()
        }}
        onBlur={() => {
          takeBest()
          list.hide()
        }}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && list.active < 0) takeBest()
          list.onKeyDown(event)
        }}
        required={required}
      />
      {list.listed ? (
        <ul className="airport-field__list" id={listId} role="listbox">
          {options.map((airport, index) => (
            <li key={airport.code} id={`${listId}-${index}`} className="airport-field__option" {...list.optionProps(index)}>
              <strong>{airport.code}</strong>
              <span>{`${airport.city} · ${airport.name}`}</span>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  )
}
