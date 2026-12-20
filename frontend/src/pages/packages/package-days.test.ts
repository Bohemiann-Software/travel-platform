import { describe, expect, it } from 'vitest'
import type { PackageResponse } from '../../api/packages'
import { packageDays } from './package-days'

const pkg = {
  id: 1,
  title: 'Lisbon',
  destination: 'Lisbon',
  durationDays: 4,
  pricePerPerson: 100,
  currency: 'EUR',
  flights: [
    { origin: 'IST', destination: 'LIS', displayOrder: 0, departureAt: '2027-01-10T08:30:00' },
    { origin: 'LIS', destination: 'IST', displayOrder: 1 },
  ],
  hotels: [
    { hotelId: 1, name: 'Avenida', nights: 2, displayOrder: 2, description: 'Nice' },
    { hotelId: 2, name: 'Baixa', nights: 1, displayOrder: 3 },
  ],
  activities: [
    { activityId: 9, name: 'Tram 28', dayNumber: 1, displayOrder: 4, startTime: '12:30' },
    { activityId: 8, name: 'Belem', dayNumber: 2, displayOrder: 5 },
  ],
  days: [{ dayNumber: 2, title: 'Belem day', body: 'Early start' }],
} as PackageResponse

describe('packageDays', () => {
  it('lists the days of the package with the admin text of each', () => {
    const days = packageDays(pkg)
    expect(days).toHaveLength(4)
    expect(days[1]).toMatchObject({ title: 'Belem day', body: 'Early start' })
    expect(days[0].title).toBeNull()
  })

  it('puts the flight first, then the check-in, then a timed activity at its time', () => {
    const first = packageDays(pkg)[0].events
    expect(first.map((event) => event.kind)).toEqual(['flight', 'activity', 'checkin', 'return'])
    expect(first[2].text).toBe('Nice')
  })

  it('checks out of one stay and into the next on the same day', () => {
    const third = packageDays(pkg)[2].events
    expect(third.map((event) => event.id)).toEqual(['out-1', 'in-2'])
  })

  it('checks out first and ends the last day with the flight home', () => {
    const last = packageDays(pkg)[3].events
    expect(last.map((event) => event.kind)).toEqual(['checkout', 'flight'])
  })

  it('leaves the hotel first and comes back to it last on a day of the stay', () => {
    const second = packageDays(pkg)[1].events
    expect(second.map((event) => event.kind)).toEqual(['leave', 'activity', 'return'])
  })
})
