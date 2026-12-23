import type { BookingSnapshot } from '../../api/bookings'
import type { PackageFlight } from '../../api/packages'

export function bookingFlights(snapshot: BookingSnapshot | null): {
  startingFlight: PackageFlight | null
  returnFlight: PackageFlight | null
} {
  const [origin, destination] = (snapshot?.route ?? '').split(' → ')
  const [returnOrigin, returnDestination] = (snapshot?.returnRoute ?? '').split(' → ')
  return {
    startingFlight: origin && destination ? {
      origin, destination, airline: snapshot?.flightName, flightNumber: snapshot?.flightNumbers,
      departureAt: snapshot?.flightDepartureAt, arrivalAt: snapshot?.flightArrivalAt,
    } : null,
    returnFlight: returnOrigin && returnDestination ? {
      origin: returnOrigin, destination: returnDestination, airline: snapshot?.returnFlightName,
      flightNumber: snapshot?.returnFlightNumbers, departureAt: snapshot?.returnFlightDepartureAt,
      arrivalAt: snapshot?.returnFlightArrivalAt, durationMinutes: snapshot?.returnFlightDurationMinutes,
      stops: snapshot?.returnFlightStops,
    } : null,
  }
}
