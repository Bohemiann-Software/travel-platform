import { describe, expect, it } from 'vitest'
import { getPackageItinerary } from '../../api/packages'
import { packageStops } from './package-stops'

describe('packageStops', () => {
  const itinerary = getPackageItinerary({
    flights: [{ origin: 'IST', destination: 'LIS', displayOrder: 0 }],
    hotels: [{ hotelId: 1, name: 'Hotel Alfama', nights: 3, displayOrder: 1, latitude: 38.71, longitude: -9.13 }],
    activities: [
      { activityId: 5, name: 'Dinner', dayNumber: 1, displayOrder: 2, latitude: 38.72, longitude: -9.14, startTime: '12:30:00' },
      { activityId: 6, name: 'Surprise', dayNumber: 1, displayOrder: 3 },
      { activityId: 7, name: 'Fado', dayNumber: 2, displayOrder: 4, latitude: 38.7, longitude: -9.12 },
    ],
  })

  it('numbers hotels and activities in the chosen order and skips the flights', () => {
    expect(packageStops(itinerary).map((stop) => [stop.number, stop.name])).toEqual([
      [1, 'Hotel Alfama'],
      [2, 'Dinner'],
      [3, 'Surprise'],
      [4, 'Fado'],
    ])
  })

  it('keeps the number of a stop without a place, which is just not drawn', () => {
    const stops = packageStops(itinerary)
    expect(stops[2].place).toBeNull()
    expect(stops.filter((stop) => stop.place).map((stop) => stop.number)).toEqual([1, 2, 4])
  })

  it('gives the time as HH:mm and leaves it empty when there is none', () => {
    const stops = packageStops(itinerary)
    expect(stops[1].time).toBe('12:30')
    expect(stops[2].time).toBeNull()
  })

  it('follows the display order when the admin changes it', () => {
    const swapped = getPackageItinerary({
      hotels: [{ hotelId: 1, name: 'Hotel', nights: 1, displayOrder: 1 }],
      activities: [{ activityId: 5, name: 'Dinner', dayNumber: 1, displayOrder: 0 }],
    })
    expect(packageStops(swapped).map((stop) => stop.name)).toEqual(['Dinner', 'Hotel'])
  })
})
