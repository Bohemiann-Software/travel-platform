import { clearOwnPackage } from './own-package'
import type { CreateBookingRequest } from '../../api/bookings'
import type { FlightOffer } from '../../api/flights'
import type { HotelSummary } from '../../api/hotels'

/** What the traveller has chosen so far: a flight, a stay, or both. It waits in the browser until it is paid or saved. */
export interface Plan {
  flight?: { offer: FlightOffer; travelers: number }
  hotel?: { hotel: HotelSummary; stay: Stay }
}

export interface Stay {
  checkIn: string
  checkOut: string
  adults: number
  rooms: number
}

const KEY = 'travel-platform.plan'

export function readPlan(): Plan {
  try {
    const raw = window.sessionStorage.getItem(KEY)
    return raw ? (JSON.parse(raw) as Plan) : {}
  } catch {
    return {}
  }
}

function write(plan: Plan): void {
  try {
    window.sessionStorage.setItem(KEY, JSON.stringify(plan))
  } catch {
    // no storage: the choice cannot wait for the next page
  }
}

/** Puts a whole plan in the browser store: a kept package being opened. */
export function writePlan(plan: Plan): void {
  write(plan)
}

export function chooseFlight(offer: FlightOffer, travelers: number): void {
  write({ ...readPlan(), flight: { offer, travelers } })
}

export function chooseHotel(hotel: HotelSummary, stay: Stay): void {
  write({ ...readPlan(), hotel: { hotel, stay } })
}

export function removeFromPlan(part: 'flight' | 'hotel'): Plan {
  const next = { ...readPlan() }
  delete next[part]
  write(next)
  return next
}

/** Forgets the choices and the own package that held them. */
export function clearPlan(): void {
  clearOwnPackage()
  try {
    window.sessionStorage.removeItem(KEY)
  } catch {
    // nothing to clear
  }
}

/** The stay that follows a flight: lands on check-in, flies back on check-out (three nights for one way). */
export function stayAfter(offer: FlightOffer): { checkIn: string; checkOut: string } {
  const first = offer.slices[0]
  const last = offer.slices[offer.slices.length - 1]
  const checkIn = (first?.arrivingAtLocal ?? '').slice(0, 10)
  if (offer.slices.length > 1 && last) return { checkIn, checkOut: last.departingAtLocal.slice(0, 10) }
  const date = new Date(`${checkIn}T12:00:00Z`)
  date.setUTCDate(date.getUTCDate() + 3)
  return { checkIn, checkOut: date.toISOString().slice(0, 10) }
}

function nightsBetween(from: string, to: string): number {
  return Math.max(1, Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000))
}

/** What the backend needs to make the booking of the flight. */
export function flightBooking(flight: NonNullable<Plan['flight']>): CreateBookingRequest {
  const { offer, travelers } = flight
  const first = offer.slices[0]
  const last = offer.slices[offer.slices.length - 1]
  const numbers = offer.slices
    .flatMap((slice) => slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`))
    .join(' + ')
  const route = `${first.originCode} → ${first.destinationCode}`
  return {
    itemType: 'FLIGHT',
    externalOfferId: offer.offerId,
    travelerCount: travelers,
    serviceStartDate: first.departingAtLocal.slice(0, 10),
    serviceEndDate: last.arrivingAtLocal.slice(0, 10),
    totalAmount: offer.totalAmount,
    currency: offer.currency,
    snapshotDetails: { flightName: `Flight ${route} · ${offer.airlineName}`, route, flightNumbers: numbers },
  }
}

/** What the backend needs to make the booking of the stay. */
export function hotelBooking(choice: NonNullable<Plan['hotel']>): CreateBookingRequest {
  const { hotel, stay } = choice
  const offer = hotel.offer
  return {
    itemType: 'HOTEL',
    externalOfferId: offer.offerId,
    travelerCount: stay.adults,
    serviceStartDate: stay.checkIn,
    serviceEndDate: stay.checkOut,
    totalAmount: offer.totalAmount,
    currency: offer.currency,
    snapshotDetails: {
      hotelName: hotel.name,
      city: hotel.city ?? undefined,
      ...(typeof hotel.latitude === 'number' && typeof hotel.longitude === 'number' ? { latitude: hotel.latitude, longitude: hotel.longitude } : {}),
      ...(hotel.address ? { address: hotel.address } : {}),
      source: hotel.source,
      externalId: hotel.externalId,
      roomName: offer.roomName,
      boardType: offer.boardType,
      rooms: stay.rooms,
      nights: nightsBetween(stay.checkIn, stay.checkOut),
      nightlyAmount: offer.nightlyAmount,
      refundable: offer.refundable,
      freeCancellationUntil: offer.freeCancellationUntil ?? null,
    },
  }
}
