import { afterEach, describe, expect, it, vi } from 'vitest'
import { searchHotels } from './hotels'

const stay = { checkIn: '2027-01-14', checkOut: '2027-01-16', adults: 1, rooms: 1 }

/** The geocoder answers with these matches; the hotel search answers with an empty page. */
function stubFetch(geocoder: () => Promise<Response>) {
  const fetch = vi.fn((input: unknown) =>
    String(input).includes('geocoding-api')
      ? geocoder()
      : Promise.resolve(new Response(JSON.stringify({ success: true, data: {} }), {
          headers: { 'Content-Type': 'application/json' },
        })),
  )
  vi.stubGlobal('fetch', fetch)
  return {
    geocoded: () => fetch.mock.calls.map(([url]) => String(url)).filter((url) => url.includes('geocoding-api')),
    searched: () => fetch.mock.calls.map(([url]) => String(url)).find((url) => url.includes('/hotels/search')),
  }
}

const matches = (code: string) => () =>
  Promise.resolve(new Response(JSON.stringify({ results: [{ country_code: code }] })))

describe('searchHotels without a country', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('asks the geocoder which country the city is in', async () => {
    const calls = stubFetch(matches('GE'))
    await searchHotels({ ...stay, city: 'Batumi', countryCode: '' })
    expect(calls.geocoded()[0]).toContain('name=Batumi')
    expect(calls.searched()).toContain('countryCode=GE')
  })

  it('does not ask for a city it already knows', async () => {
    const calls = stubFetch(matches('US'))
    await searchHotels({ ...stay, city: 'London', countryCode: '' })
    expect(calls.geocoded()).toHaveLength(0)
    expect(calls.searched()).toContain('countryCode=GB')
  })

  it('leaves a chosen country alone', async () => {
    const calls = stubFetch(matches('GE'))
    await searchHotels({ ...stay, city: 'Artvin', countryCode: 'TR' })
    expect(calls.geocoded()).toHaveLength(0)
  })

  it('takes Türkiye when the geocoder cannot be reached', async () => {
    const calls = stubFetch(() => Promise.reject(new TypeError('offline')))
    await searchHotels({ ...stay, city: 'Rize', countryCode: '' })
    expect(calls.searched()).toContain('countryCode=TR')
  })
})
