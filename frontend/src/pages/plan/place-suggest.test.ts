import { describe, expect, it } from 'vitest'
import { suggestPlaces } from './place-suggest'

describe('suggestPlaces', () => {
  it('finds a city by its first letters and shows its country', () => {
    const found = suggestPlaces('lis')
    expect(found[0]).toMatchObject({ city: 'Lisbon', countryCode: 'PT' })
  })

  it('finds the cities of a country by the country name or code', () => {
    expect(suggestPlaces('tur').map((place) => place.city)).toContain('Istanbul')
    expect(suggestPlaces('TR').map((place) => place.city)).toContain('Ankara')
  })

  it('says nothing for an empty box', () => {
    expect(suggestPlaces('  ')).toEqual([])
  })
})
