import type { FlightOffer } from '../../api/flights'
import type { HotelSummary } from '../../api/hotels'
import { addItineraryItem, createTrip, getTrip, getTrips, updateItineraryItem, type TripResponse } from '../../api/trips'
import { airportPlace, countryOfCity } from '../flights/airport-coordinates'
import { daysBetween } from '../home/trip-week'

function plain(text: string): string {
  return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim()
}

/** The city a flight arrives in, in the words of the trip: "Lisbon" for LIS. */
export function arrivalCity(offer: FlightOffer): string {
  const last = offer.slices[offer.slices.length - 1]
  const code = offer.slices[0]?.destinationCode ?? last?.destinationCode ?? ''
  return airportPlace(code)?.city ?? code
}

/** HH:mm:ss from an airport-local date-time such as 2027-01-20T07:10:00. */
function timeOf(local: string): string | undefined {
  const match = /T(\d{2}:\d{2})/.exec(local)
  return match ? `${match[1]}:00` : undefined
}

/**
 * Puts a flight into My trips. It goes into the trip to the same city that already covers the dates of the
 * flight; when there is none, a new trip is made with the dates of the flight. Every direction of the offer
 * becomes one item on the day it leaves. Nothing is booked or paid here: this only plans.
 */
export async function addFlightToTrip(offer: FlightOffer, travelers = 1, tripId?: number): Promise<TripResponse> {
  const first = offer.slices[0]
  const last = offer.slices[offer.slices.length - 1]
  if (!first || !last) throw new Error('This flight has no route to save.')
  const start = first.departingAtLocal.slice(0, 10)
  const end = last.arrivingAtLocal.slice(0, 10)
  const city = arrivalCity(offer)

  const trip = tripId
    ? await getTrip(tripId)
    : ((await getTrips()).find(
        (candidate) =>
          plain(candidate.destination) === plain(city) && candidate.startDate <= start && candidate.endDate >= end,
      ) ?? (await createTrip({ title: `Trip to ${city}`, destination: city, startDate: start, endDate: end })))

  const route = `${first.originCode} → ${first.destinationCode}`
  const flightNumbers = offer.slices
    .flatMap((slice) => slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`))
    .join(' + ')
  // the whole offer is booked once, with the first direction: the draft rides on it
  const draftOf = (lines: { day: number; id: number }[]) => JSON.stringify({
    lines,
    itemType: 'FLIGHT',
    externalOfferId: offer.offerId,
    travelerCount: travelers,
    serviceStartDate: start,
    serviceEndDate: end,
    totalAmount: offer.totalAmount,
    currency: offer.currency,
    snapshotDetails: { flightName: `Flight ${route} · ${offer.airlineName}`, route, flightNumbers },
  })

  const made: { day: number; id: number; title: string; time?: string; notes: string }[] = []
  for (const slice of offer.slices) {
    const day = daysBetween(trip.startDate, slice.departingAtLocal.slice(0, 10)) + 1
    const numbers = slice.segments.map((segment) => `${segment.carrierCode}${segment.flightNumber}`).join(' + ')
    const title = `Flight ${slice.originCode} → ${slice.destinationCode} · ${offer.airlineName}`
    const time = timeOf(slice.departingAtLocal)
    const notes = [numbers, `${slice.departingAtLocal.slice(0, 16).replace('T', ' ')} → ${slice.arrivingAtLocal.slice(0, 16).replace('T', ' ')}`]
      .filter(Boolean)
      .join('\n')
    const item = await addItineraryItem(trip.id, day, {
      itemType: 'FLIGHT',
      title,
      startTime: time,
      notes,
      bookingDraft: made.length === 0 ? draftOf([]) : undefined,
    })
    made.push({ day, id: item.id, title, time, notes })
  }
  // the first item carries the draft and knows the other lines of the same flight, to remove them together
  const [firstItem, ...others] = made
  if (others.length > 0) {
    await updateItineraryItem(trip.id, firstItem.day, firstItem.id, {
      itemType: 'FLIGHT',
      title: firstItem.title,
      startTime: firstItem.time,
      notes: firstItem.notes,
      bookingDraft: draftOf(others.map(({ day, id }) => ({ day, id }))),
    })
  }
  return trip
}

/** The hotel search that follows a flight: the city it lands in, from the day it lands to the day it flies back. */
export function hotelStayAfter(offer: FlightOffer): {
  city: string
  countryCode: string | null
  checkIn: string
  checkOut: string
} {
  const first = offer.slices[0]
  const last = offer.slices[offer.slices.length - 1]
  const city = arrivalCity(offer)
  const checkIn = (first?.arrivingAtLocal ?? first?.departingAtLocal ?? '').slice(0, 10)
  // a return flight ends the stay; a one-way flight gets three nights
  const checkOut =
    offer.slices.length > 1 && last
      ? last.departingAtLocal.slice(0, 10)
      : addDays(checkIn, 3)
  return { city, countryCode: countryOfCity(city), checkIn, checkOut }
}

function addDays(iso: string, days: number): string {
  const date = new Date(`${iso}T12:00:00Z`)
  date.setUTCDate(date.getUTCDate() + days)
  return date.toISOString().slice(0, 10)
}

function money(amount: number, currency: string): string {
  return new Intl.NumberFormat('en-GB', { style: 'currency', currency, maximumFractionDigits: 0 }).format(amount)
}

/**
 * Puts a stay into My trips, on the day of check-in. With a trip id (the flight chosen just before) it goes into
 * that trip; without one it goes into the trip to the same city that covers the dates, or into a new trip.
 * Nothing is booked or paid here: this only plans.
 */
export async function addHotelToTrip(
  hotel: HotelSummary,
  stay: { checkIn: string; checkOut: string; adults?: number; rooms?: number },
  tripId?: number,
): Promise<TripResponse> {
  const city = hotel.city ?? ''
  const trip = tripId
    ? await getTrip(tripId)
    : ((await getTrips()).find(
        (candidate) =>
          plain(candidate.destination) === plain(city) &&
          candidate.startDate <= stay.checkIn &&
          candidate.endDate >= stay.checkOut,
      ) ??
      (await createTrip({
        title: `Trip to ${city || hotel.name}`,
        destination: city || hotel.name,
        startDate: stay.checkIn,
        endDate: stay.checkOut,
      })))

  const nights = Math.max(1, daysBetween(stay.checkIn, stay.checkOut))
  const lastDay = daysBetween(trip.startDate, trip.endDate) + 1
  const day = Math.min(Math.max(daysBetween(trip.startDate, stay.checkIn) + 1, 1), lastDay)
  const offer = hotel.offer
  const notes = [
    hotel.address,
    `Check-in ${stay.checkIn} · check-out ${stay.checkOut} · ${nights} night${nights === 1 ? '' : 's'}`,
    offer ? `${offer.roomName} · ${money(offer.nightlyAmount, offer.currency)} per night · ${money(offer.totalAmount, offer.currency)} in total` : null,
  ]
    .filter(Boolean)
    .join('\n')
  const draft = offer
    ? JSON.stringify({
        itemType: 'HOTEL',
        externalOfferId: offer.offerId,
        travelerCount: stay.adults ?? 2,
        serviceStartDate: stay.checkIn,
        serviceEndDate: stay.checkOut,
        totalAmount: offer.totalAmount,
        currency: offer.currency,
        snapshotDetails: {
          hotelName: hotel.name,
          city: hotel.city ?? undefined,
          source: hotel.source,
          externalId: hotel.externalId,
          roomName: offer.roomName,
          boardType: offer.boardType,
          rooms: stay.rooms ?? 1,
          nights,
          nightlyAmount: offer.nightlyAmount,
          refundable: offer.refundable,
          freeCancellationUntil: offer.freeCancellationUntil ?? null,
        },
      })
    : undefined
  await addItineraryItem(trip.id, day, {
    itemType: 'HOTEL',
    title: `Hotel ${hotel.name}`,
    notes,
    bookingDraft: draft,
  })
  return trip
}
