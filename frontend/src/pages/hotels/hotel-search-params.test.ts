import { describe, expect, it } from 'vitest'
import {
  defaultStay,
  isSearchable,
  nightsBetween,
  parseSearchParams,
  toSearchParams,
} from './hotel-search-params'

const TODAY = new Date('2026-11-30T10:00:00Z')

describe('hotel search parameters', () => {
  it('defaults to a two night stay three weeks out, so the first visit returns offers', () => {
    const stay = defaultStay(TODAY)

    expect(stay.checkIn).toBe('2026-12-21')
    expect(stay.checkOut).toBe('2026-12-23')
    expect(nightsBetween(stay.checkIn, stay.checkOut)).toBe(2)
  })

  it('reads a complete search out of the query string', () => {
    const query = parseSearchParams(
      new URLSearchParams(
        'city=Istanbul&countryCode=tr&checkIn=2026-12-20&checkOut=2026-12-22&adults=3&rooms=2' +
          '&currency=usd&minPrice=40&maxPrice=120&minRating=4&stars=4&stars=5' +
          '&amenities=WIFI&amenities=SPA&boardType=BREAKFAST&sort=RATING_DESC&page=2&size=20',
      ),
      TODAY,
    )

    expect(query).toMatchObject({
      city: 'Istanbul',
      countryCode: 'TR',
      checkIn: '2026-12-20',
      checkOut: '2026-12-22',
      adults: 3,
      rooms: 2,
      currency: 'USD',
      minPrice: 40,
      maxPrice: 120,
      minRating: 4,
      boardType: 'BREAKFAST',
      sort: 'RATING_DESC',
      page: 2,
      size: 20,
    })
    expect(query.stars).toEqual([4, 5])
    expect(query.amenities).toEqual(['WIFI', 'SPA'])
  })

  it('fills in the gaps instead of sending half a search to the provider', () => {
    const query = parseSearchParams(new URLSearchParams('city=Izmir'), TODAY)

    expect(query.countryCode).toBe('TR')
    expect(query.checkIn).toBe('2026-12-21')
    expect(query.adults).toBe(2)
    expect(query.rooms).toBe(1)
    expect(query.currency).toBe('EUR')
    expect(query.sort).toBe('PRICE_ASC')
    expect(query.page).toBe(0)
  })

  it('infers the country code from the city instead of defaulting every city to TR', () => {
    expect(parseSearchParams(new URLSearchParams('city=New York'), TODAY).countryCode).toBe('US')
    expect(parseSearchParams(new URLSearchParams('city=Unknownville'), TODAY).countryCode).toBeUndefined()
    expect(parseSearchParams(new URLSearchParams(''), TODAY).countryCode).toBeUndefined()
  })

  it('drops values the backend would reject anyway', () => {
    const query = parseSearchParams(
      new URLSearchParams(
        'city=Izmir&adults=0&rooms=-3&stars=9&stars=4&amenities=WIFI&amenities=NOT_A_CODE' +
          '&boardType=SOMETHING&sort=WHATEVER&minPrice=abc&page=-5',
      ),
      TODAY,
    )

    expect(query.adults).toBe(2)
    expect(query.rooms).toBe(1)
    expect(query.stars).toEqual([4])
    expect(query.amenities).toEqual(['WIFI'])
    expect(query.boardType).toBeUndefined()
    expect(query.sort).toBe('PRICE_ASC')
    expect(query.minPrice).toBeUndefined()
    expect(query.page).toBe(0)
  })

  it('writes a search back into a shareable query string and survives a round trip', () => {
    const original = parseSearchParams(
      new URLSearchParams(
        'city=Antalya&checkIn=2026-12-20&checkOut=2026-12-24&adults=2&rooms=1&currency=EUR' +
          '&stars=5&amenities=WIFI&amenities=POOL&boardType=ALL_INCLUSIVE&sort=PRICE_DESC',
      ),
      TODAY,
    )

    const roundTripped = parseSearchParams(toSearchParams(original), TODAY)

    expect(roundTripped).toEqual(original)
  })

  it('leaves empty filters out of the query string', () => {
    const params = toSearchParams(
      parseSearchParams(new URLSearchParams('city=Bodrum'), TODAY),
    )

    expect(params.has('minPrice')).toBe(false)
    expect(params.has('boardType')).toBe(false)
    expect(params.has('page')).toBe(false)
    expect(params.get('city')).toBe('Bodrum')
  })

  it('refuses to search without a city or with a stay of zero nights', () => {
    const base = parseSearchParams(new URLSearchParams('city=Istanbul'), TODAY)

    expect(isSearchable(base)).toBe(true)
    expect(isSearchable({ ...base, city: '   ' })).toBe(false)
    expect(isSearchable({ ...base, checkOut: base.checkIn })).toBe(false)
    expect(isSearchable({ ...base, checkOut: '2026-12-01' })).toBe(false)
  })
})
