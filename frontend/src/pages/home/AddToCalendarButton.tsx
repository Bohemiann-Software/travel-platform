import { useState } from 'react'
import { useAuth } from '../../auth/auth-context'
import { inCalendar, toggleCalendar } from './calendar-store'

/** Puts a booking or a kept package on the calendar of the home page, and takes it off again. */
export function AddToCalendarButton({ calendarKey }: { calendarKey: string }) {
  const { user } = useAuth()
  const userId = user?.id ?? 0
  const [added, setAdded] = useState(() => inCalendar(userId, calendarKey))
  return (
    <button
      type="button"
      className={`btn btn--secondary btn--sm calendar-toggle${added ? ' is-added' : ''}`}
      aria-pressed={added}
      onClick={() => setAdded(toggleCalendar(userId, calendarKey))}
    >
      {added ? 'Added ✓' : 'Add to calendar'}
    </button>
  )
}
