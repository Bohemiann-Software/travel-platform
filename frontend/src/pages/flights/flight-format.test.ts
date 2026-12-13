import { describe, expect, it } from 'vitest'
import { dayOffset, formatDuration, localDay, localTime, minutesLeft, stopsLabel } from './flight-format'
import { compareHref, isSearchable, parseSearchParams, toSearchParams } from './flight-search-params'
import { offer } from './test-data'

describe('flight formatting', () => {
  it('formats durations', () => {
    expect(formatDuration(275)).toBe('4h 35m')
    expect(formatDuration(60)).toBe('1h')
    expect(formatDuration(45)).toBe('45m')
  })

  it('reads local times as written, without time zone conversion', () => {
    expect(localTime('2027-01-10T08:30:00')).toBe('08:30')
    expect(localDay('2027-01-10T08:30:00')).toBe('Sun 10 Jan')
    expect(dayOffset('2027-01-10T23:00:00', '2027-01-11T02:00:00')).toBe(1)
  })

  it('labels stops', () => {
    expect(stopsLabel(0)).toBe('direct')
    expect(stopsLabel(1, ['SAW'])).toBe('1 stop · SAW')
  })

  it('counts the minutes left and never goes negative', () => {
    const now = Date.parse('2027-01-01T10:00:00Z')
    expect(minutesLeft('2027-01-01T10:20:00Z', now)).toBe(20)
    expect(minutesLeft('2027-01-01T09:00:00Z', now)).toBe(0)
    expect(minutesLeft(null, now)).toBeNull()
  })
})

describe('flight search params', () => {
  const today = new Date('2026-12-10T00:00:00Z')

  it('round-trips a search through the url', () => {
    const query = parseSearchParams(
      new URLSearchParams('origin=ist&destination=lhr&departureDate=2027-01-10&adults=2&children=1&airlines=TK&sort=BEST_VALUE'),
      today,
    )
    expect(query.origin).toBe('IST')
    expect(query.adults).toBe(2)
    expect(parseSearchParams(toSearchParams(query), today)).toEqual(query)
  })

  it('clamps passengers: at most 9 seats and one infant per adult', () => {
    const query = parseSearchParams(new URLSearchParams('adults=20&children=20&infants=20'), today)
    expect(query.adults).toBe(9)
    expect(query.children).toBe(8)
    expect(query.infants).toBe(9)
    expect(isSearchable({ ...query, origin: 'IST', destination: 'LHR' })).toBe(false)
  })

  it('needs two different airports', () => {
    const base = parseSearchParams(new URLSearchParams('origin=IST&destination=IST'), today)
    expect(isSearchable(base)).toBe(false)
    expect(isSearchable({ ...base, destination: 'LHR' })).toBe(true)
  })

  it('builds the compare link with the offers and passengers', () => {
    const query = parseSearchParams(new URLSearchParams('origin=IST&destination=LHR&adults=2'), today)
    const href = compareHref([offer(), offer({ offerId: 'off_2' })], query)
    const params = new URL(href, 'http://x').searchParams
    expect(params.get('ids')).toBe('off_1,off_2')
    expect(params.get('adults')).toBe('2')
  })
})
