import { useEffect, useId, useState } from 'react'
import { Input } from '../../components'
import { searchAirports, type Airport } from '../../api/flights'

/**
 * Three-letter airport code with suggestions from `/flights/airports`
 * (accent-insensitive search on code, city and name). The suggestions are only
 * a convenience: typing the IATA code by hand always works, and a failed
 * suggestion request is ignored.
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
  const [airports, setAirports] = useState<Airport[]>([])

  useEffect(() => {
    const text = value.trim()
    if (text.length < 2 || text.length > 3) return
    let cancelled = false
    searchAirports(text)
      .then((found) => {
        if (!cancelled && Array.isArray(found)) setAirports(found)
      })
      .catch(() => {
        /* suggestions are optional */
      })
    return () => {
      cancelled = true
    }
  }, [value])

  return (
    <>
      <Input
        id={id}
        value={value}
        placeholder={placeholder}
        maxLength={3}
        autoComplete="off"
        list={listId}
        onChange={(event) => onChange(event.target.value.toUpperCase())}
        required={required}
      />
      <datalist id={listId}>
        {airports.map((airport) => (
          <option key={airport.code} value={airport.code}>
            {airport.city} · {airport.name}
          </option>
        ))}
      </datalist>
    </>
  )
}
