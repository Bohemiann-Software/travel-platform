import { describe, expect, it } from 'vitest'
import type { Booking } from '../../api/bookings'
import { flightPlaces, hotelPlace, routeCodes } from './booking-places'

const base = { id: 1, itemType: 'HOTEL', serviceStartDate: '2027-01-09', serviceEndDate: '2027-01-11', travelerCount: 2 } as Booking

describe('booking places', () => {
  it('reads the airport codes of a route', () => {
    expect(routeCodes('IST → LIS')).toEqual(['IST', 'LIS'])
    expect(routeCodes(undefined)).toEqual([])
  })

  it('puts the airports of a flight on the map, leaving the unknown ones out', () => {
    const places = flightPlaces({ ...base, itemType: 'FLIGHT', snapshotDetails: { route: 'IST → ZZZ' } })
    expect(places.map((place) => place.id)).toEqual(['airport-IST'])
  })

  it('uses the position kept with the hotel booking', () => {
    const result = hotelPlace({ ...base, snapshotDetails: { hotelName: 'Alfama', latitude: 38.7, longitude: -9.1 } })
    expect(result.exact).toBe(true)
    expect(result.place).toMatchObject({ lat: 38.7, lon: -9.1, tone: 'hotel' })
  })

  it('takes the position the hotel gave when the booking has none, and the city centre as the last resort', () => {
    expect(hotelPlace(base, { latitude: 1, longitude: 2 }).place).toMatchObject({ lat: 1, lon: 2 })
    const city = hotelPlace({ ...base, snapshotDetails: { hotelName: 'Golden Horn', city: 'Istanbul' } })
    expect(city.exact).toBe(false)
    expect(city.place?.name).toContain('city centre')
  })
})
