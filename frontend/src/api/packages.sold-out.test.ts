import { describe, expect, it } from 'vitest'
import { isSoldOut, type PackageResponse } from './packages'

const trip = (departures: [string, number | null][]) =>
  ({
    departures: departures.map(([departureDate, remainingCapacity]) => ({ departureDate, remainingCapacity, capacity: 10 })),
  }) as PackageResponse

describe('isSoldOut', () => {
  it('is true only when every departure still to come is full', () => {
    expect(isSoldOut(trip([['2027-01-05', 0], ['2027-01-12', 0]]), '2027-01-01')).toBe(true)
    expect(isSoldOut(trip([['2027-01-05', 0], ['2027-01-12', 3]]), '2027-01-01')).toBe(false)
  })

  it('ignores departures that left and does not guess an unknown count', () => {
    expect(isSoldOut(trip([['2026-12-01', 5], ['2027-01-05', 0]]), '2027-01-01')).toBe(true)
    expect(isSoldOut(trip([['2027-01-05', null]]), '2027-01-01')).toBe(false)
  })
})
