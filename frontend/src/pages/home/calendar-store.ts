/**
 * The things a traveller put on the calendar of the home page: a kept package (`package:<id>`) or a booking that is
 * paid (`booking:<id>`). The choice is kept in this browser, one list for each signed-in user.
 */
const key = (userId: number) => `travel-platform.calendar.${userId}`

export const bookingKey = (id: number) => `booking:${id}`
export const packageKey = (id: string) => `package:${id}`

export function listCalendar(userId: number): string[] {
  try {
    const raw = window.localStorage.getItem(key(userId))
    const found = raw ? (JSON.parse(raw) as unknown) : []
    return Array.isArray(found) ? found.filter((item): item is string => typeof item === 'string') : []
  } catch {
    return []
  }
}

export function inCalendar(userId: number, item: string): boolean {
  return listCalendar(userId).includes(item)
}

/** Puts the item on the calendar, or takes it off when it is there. Gives back whether it is on it now. */
export function toggleCalendar(userId: number, item: string): boolean {
  const all = listCalendar(userId)
  const added = !all.includes(item)
  const next = added ? [...all, item] : all.filter((other) => other !== item)
  try {
    window.localStorage.setItem(key(userId), JSON.stringify(next))
  } catch {
    // storage is full or off: the choice stays in the page only
  }
  return added
}
