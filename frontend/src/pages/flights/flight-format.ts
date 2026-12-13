import type { FlightOffer } from '../../api/flights'

/** Formatting helpers shared by the flight pages. */

/** 275 -> "4h 35m"; 60 -> "1h"; 45 -> "45m". */
export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (hours === 0) return `${rest}m`
  return rest === 0 ? `${hours}h` : `${hours}h ${rest}m`
}

/**
 * "08:30" from a local date-time without offset. Duffel gives airport-local
 * times, so the string is read as written and never passed through Date
 * (which would shift it into the browser's time zone).
 */
export function localTime(local: string): string {
  const match = /T(\d{2}):(\d{2})/.exec(local)
  return match ? `${match[1]}:${match[2]}` : local
}

/** "Sun 10 Jan" from a local date-time, again without time zone conversion. */
export function localDay(local: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(local)
  if (!match) return local
  const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])))
  return date.toLocaleDateString('en-GB', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    timeZone: 'UTC',
  })
}

/** Whole days between the dates of two local date-times (for "+1"). */
export function dayOffset(departLocal: string, arriveLocal: string): number {
  const a = Date.parse(departLocal.slice(0, 10))
  const b = Date.parse(arriveLocal.slice(0, 10))
  if (Number.isNaN(a) || Number.isNaN(b)) return 0
  return Math.round((b - a) / 86_400_000)
}

export function money(amount: number, currency: string, fractionDigits = 0): string {
  return new Intl.NumberFormat('en-GB', {
    style: 'currency',
    currency,
    currencyDisplay: 'narrowSymbol',
    maximumFractionDigits: fractionDigits,
    minimumFractionDigits: fractionDigits,
  }).format(amount)
}

export function stopsLabel(stops: number, stopAirports: string[] = []): string {
  if (stops === 0) return 'direct'
  const where = stopAirports.length > 0 ? ` · ${stopAirports.join(', ')}` : ''
  return `${stops} stop${stops === 1 ? '' : 's'}${where}`
}

/** Minutes left until `expiresAt`, never negative; null when there is no expiry. */
export function minutesLeft(expiresAt: string | null | undefined, now: number = Date.now()): number | null {
  if (!expiresAt) return null
  const end = Date.parse(expiresAt)
  if (Number.isNaN(end)) return null
  return Math.max(0, Math.ceil((end - now) / 60_000))
}

export function passengerLabel(adults: number, children: number, infants: number): string {
  const parts = [`${adults} adult${adults === 1 ? '' : 's'}`]
  if (children > 0) parts.push(`${children} child${children === 1 ? '' : 'ren'}`)
  if (infants > 0) parts.push(`${infants} infant${infants === 1 ? '' : 's'}`)
  return parts.join(', ')
}

/** Flight numbers of every segment of an offer, "TK 1980 · TK 1981". */
export function flightNumbers(offer: FlightOffer): string {
  return offer.slices
    .flatMap((slice) => slice.segments.map((segment) => `${segment.carrierCode} ${segment.flightNumber}`))
    .join(' · ')
}

/** "TK 1980": the first flight of the offer, how the design names an option. */
export function shortName(offer: FlightOffer): string {
  const first = offer.slices[0]?.segments[0]
  return first ? `${first.carrierCode} ${first.flightNumber}` : offer.airlineName
}
