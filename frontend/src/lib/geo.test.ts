import { describe, expect, it } from 'vitest'
import { directionsUrl, distanceKm, estimateMinutes, formatKm, formatMinutes, greatCircle } from './geo'

const ist = { lat: 41.2753, lon: 28.7519 }
const lis = { lat: 38.7742, lon: -9.1342 }

describe('geo', () => {
  it('measures Istanbul to Lisbon at about 3,200 km', () => {
    expect(distanceKm(ist, lis)).toBeGreaterThan(3150)
    expect(distanceKm(ist, lis)).toBeLessThan(3300)
  })

  it('draws an arc that starts and ends at the two places', () => {
    const arc = greatCircle(ist, lis, 10)
    expect(arc).toHaveLength(11)
    expect(arc[0].lat).toBeCloseTo(ist.lat, 3)
    expect(arc[10].lon).toBeCloseTo(lis.lon, 3)
  })
})


describe('travel estimates', () => {
  it('estimates longer for walking than for driving', () => {
    expect(estimateMinutes(2, 'walking')).toBeGreaterThan(estimateMinutes(2, 'driving'))
    expect(estimateMinutes(0, 'walking')).toBe(1)
  })

  it('writes minutes and distances for people', () => {
    expect(formatMinutes(45)).toBe('45 min')
    expect(formatMinutes(125)).toBe('2 h 5 min')
    expect(formatKm(0.9)).toBe('900 m')
    expect(formatKm(3.46)).toBe('3.5 km')
    expect(formatKm(42.4)).toBe('42 km')
  })

  it('builds a directions link for a travel mode', () => {
    const url = directionsUrl({ lat: 41, lon: 29 }, { lat: 40.9, lon: 29.1 }, 'transit')
    expect(url).toContain('origin=41%2C29')
    expect(url).toContain('travelmode=transit')
  })
})
