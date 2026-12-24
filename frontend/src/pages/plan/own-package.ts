import type { Plan } from './plan-store'

/** The package the traveller is putting together day by day. The flight and the stay live in the plan store. */
export interface OwnActivity {
  id: string
  /** yyyy-mm-dd */
  day: string
  title: string
  /** HH:mm or empty */
  time: string
  /** Where it is, when the traveller gave a place; without one it is not on the map. */
  lat?: number
  lon?: number
  /** Pictures the traveller added (addresses of uploaded files). */
  photos?: string[]
}

export interface OwnPackage {
  /** Set once the package is kept in My packages. */
  savedId?: string
  /** The name the traveller gave the package; the city when there is none. */
  name?: string
  /** The picture the traveller chose for the card in My packages (address of an uploaded file). */
  coverPhoto?: string
  city: string
  /** Two-letter ISO country code of the destination city, when known. */
  countryCode?: string
  /** IATA code of the airport the flight leaves from; empty until chosen. */
  origin: string
  /** The order of the blocks of a day, as the traveller dragged them: 'flight', 'stay' or 'a:<activity id>'. */
  order?: Record<string, string[]>
  startDate: string
  endDate: string
  travelers: number
  activities: OwnActivity[]
}

const KEY = 'travel-platform.own-package'

export function readOwnPackage(): OwnPackage | null {
  try {
    const raw = window.sessionStorage.getItem(KEY)
    return raw ? (JSON.parse(raw) as OwnPackage) : null
  } catch {
    return null
  }
}

export function writeOwnPackage(value: OwnPackage): void {
  try {
    window.sessionStorage.setItem(KEY, JSON.stringify(value))
  } catch {
    // no storage: the plan cannot wait for the next page
  }
}

export function clearOwnPackage(): void {
  try {
    window.sessionStorage.removeItem(KEY)
  } catch {
    // nothing to clear
  }
}

/** Every date from start to end, both included. */
export function daysOf(startDate: string, endDate: string): string[] {
  const days: string[] = []
  const date = new Date(`${startDate}T12:00:00Z`)
  const end = new Date(`${endDate}T12:00:00Z`)
  while (date <= end && days.length < 60) {
    days.push(date.toISOString().slice(0, 10))
    date.setUTCDate(date.getUTCDate() + 1)
  }
  return days
}

/** The directions of the chosen flight that leave on this day. A two-way ticket shows on both of its dates. */
export function flightSlicesOn(plan: Plan, day: string) {
  return (plan.flight?.offer.slices ?? []).filter((slice) => slice.departingAtLocal.slice(0, 10) === day)
}

/** The stay is on every night of it: three nights are three days. The day of leaving is not one of them. */
export function stayOn(plan: Plan, day: string) {
  const choice = plan.hotel
  return choice && choice.stay.checkIn <= day && day < choice.stay.checkOut ? choice : null
}

/** The stay of the day of leaving: the room is given back that morning. */
export function checkOutOn(plan: Plan, day: string) {
  const choice = plan.hotel
  return choice && choice.stay.checkOut === day ? choice : null
}

export function activitiesOn(own: OwnPackage, day: string): OwnActivity[] {
  return own.activities
    .filter((activity) => activity.day === day)
    .sort((a, b) => (a.time || '99:99').localeCompare(b.time || '99:99'))
}

export interface Block {
  id: string
  kind: 'flight' | 'stay' | 'checkout' | 'activity'
  activity?: OwnActivity
}

/**
 * The blocks that exist on a day, in the order the traveller left them (the check-out of the morning, the flight,
 * the stay, then things by time at first).
 */
export function blocksOn(own: OwnPackage, plan: Plan, day: string): Block[] {
  const present: Block[] = []
  if (checkOutOn(plan, day)) present.push({ id: 'checkout', kind: 'checkout' })
  if (flightSlicesOn(plan, day).length > 0) present.push({ id: 'flight', kind: 'flight' })
  if (stayOn(plan, day)) present.push({ id: 'stay', kind: 'stay' })
  for (const activity of activitiesOn(own, day)) present.push({ id: `a:${activity.id}`, kind: 'activity', activity })
  const saved = own.order?.[day] ?? []
  const rank = (block: Block) => {
    const at = saved.indexOf(block.id)
    return at === -1 ? Number.MAX_SAFE_INTEGER : at
  }
  // stable: blocks the traveller never placed keep their default order, after the placed ones
  return present
    .map((block, index) => ({ block, index }))
    .sort((a, b) => rank(a.block) - rank(b.block) || a.index - b.index)
    .map((entry) => entry.block)
}

/** The same day with the block `id` taken to the place of the block `before` (the end when `before` is null). */
export function moveBlock(own: OwnPackage, plan: Plan, day: string, id: string, before: string | null): OwnPackage {
  const ids = blocksOn(own, plan, day).map((block) => block.id).filter((value) => value !== id)
  const at = before === null ? ids.length : ids.indexOf(before)
  ids.splice(at === -1 ? ids.length : at, 0, id)
  return { ...own, order: { ...(own.order ?? {}), [day]: ids } }
}
