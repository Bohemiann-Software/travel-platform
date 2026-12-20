import { afterEach, describe, expect, it, vi } from 'vitest'
import { offer } from '../flights/test-data'
import type { HotelSummary } from '../../api/hotels'
import { addFlightToTrip, addHotelToTrip, arrivalCity, hotelStayAfter } from './save-to-trip'

function json(data: unknown) {
  return new Response(JSON.stringify({ success: true, message: 'ok', data }), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  })
}

const lisbon = offer({
  slices: [
    {
      ...offer().slices[0],
      originCode: 'IST',
      destinationCode: 'LIS',
      departingAtLocal: '2027-01-20T07:10:00',
      arrivingAtLocal: '2027-01-20T11:41:00',
    },
    {
      ...offer().slices[0],
      originCode: 'LIS',
      destinationCode: 'IST',
      departingAtLocal: '2027-01-24T17:15:00',
      arrivingAtLocal: '2027-01-24T22:00:00',
    },
  ],
})

function stub(trips: unknown[]) {
  const calls: { method: string; path: string; body: unknown }[] = []
  vi.stubGlobal(
    'fetch',
    vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const { pathname } = new URL(String(input))
      const method = init?.method ?? 'GET'
      const body = init?.body ? JSON.parse(String(init.body)) : undefined
      calls.push({ method, path: pathname, body })
      if (method === 'GET') {
        const one = /\/trips\/(\d+)$/.exec(pathname)
        return Promise.resolve(json(one ? (trips as { id: number }[]).find((trip) => trip.id === Number(one[1])) : trips))
      }
      if (pathname.endsWith('/trips')) {
        return Promise.resolve(json({ id: 9, days: [], ...body }))
      }
      return Promise.resolve(json({ id: 1, ...body }))
    }),
  )
  return calls
}

describe('addFlightToTrip', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('names the arrival city from the airport', () => {
    expect(arrivalCity(lisbon)).toBe('Lisbon')
  })

  it('makes a trip with the dates of the flight and puts each direction on its day', async () => {
    const calls = stub([])

    const trip = await addFlightToTrip(lisbon)

    expect(trip.title).toBe('Trip to Lisbon')
    const created = calls.find((call) => call.method === 'POST' && call.path.endsWith('/trips'))
    expect(created?.body).toMatchObject({ destination: 'Lisbon', startDate: '2027-01-20', endDate: '2027-01-24' })
    const items = calls.filter((call) => call.method === 'POST' && call.path.includes('/days/'))
    expect(items.map((call) => call.path)).toEqual(['/api/v1/trips/9/days/1/items', '/api/v1/trips/9/days/5/items'])
    expect(items[0].body).toMatchObject({ itemType: 'FLIGHT', startTime: '07:10:00' })
  })

  it('uses the trip to the same city that already covers the dates', async () => {
    const calls = stub([
      { id: 3, title: 'Lisbon break', destination: 'lisbon', startDate: '2027-01-19', endDate: '2027-01-25', days: [] },
    ])

    const trip = await addFlightToTrip(lisbon)

    expect(trip.id).toBe(3)
    expect(calls.some((call) => call.method === 'POST' && call.path.endsWith('/trips'))).toBe(false)
    expect(calls.filter((call) => call.method === 'POST' && call.path.includes('/days/')).map((call) => call.path)).toEqual([
      '/api/v1/trips/3/days/2/items',
      '/api/v1/trips/3/days/6/items',
    ])
  })
})

const stay: HotelSummary = {
  hotelId: null,
  source: 'MOCK',
  externalId: 'h1',
  name: 'Hotel del Corso',
  city: 'Lisbon',
  address: 'Rua Augusta 1',
  ourRating: { average: null, count: 0 },
  amenities: [],
  offer: {
    offerId: 'o1',
    roomName: 'Double room',
    boardType: 'BREAKFAST',
    nightlyAmount: 90,
    totalAmount: 360,
    currency: 'EUR',
    refundable: true,
  },
}

describe('the stay after a flight', () => {
  it('lands in the city on the day of arrival and flies back on the last day', () => {
    expect(hotelStayAfter(lisbon)).toEqual({
      city: 'Lisbon',
      countryCode: 'PT',
      checkIn: '2027-01-20',
      checkOut: '2027-01-24',
    })
  })

  it('gives a one-way flight three nights', () => {
    const oneWay = offer({ slices: [lisbon.slices[0]] })
    expect(hotelStayAfter(oneWay).checkOut).toBe('2027-01-23')
  })
})

describe('addHotelToTrip', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('puts the stay into the trip of the flight, on the day of check-in, with its details', async () => {
    const calls = stub([
      { id: 7, title: 'Trip to Lisbon', destination: 'Lisbon', startDate: '2027-01-20', endDate: '2027-01-24', days: [] },
    ])

    const trip = await addHotelToTrip(stay, { checkIn: '2027-01-20', checkOut: '2027-01-24' }, 7)

    expect(trip.id).toBe(7)
    const added = calls.find((call) => call.method === 'POST')
    expect(added?.path).toBe('/api/v1/trips/7/days/1/items')
    expect(added?.body).toMatchObject({ itemType: 'HOTEL', title: 'Hotel Hotel del Corso' })
    expect(String((added?.body as { notes: string }).notes)).toContain('4 nights')
  })

  it('makes a trip of its own when the stay comes without a flight', async () => {
    const calls = stub([])

    await addHotelToTrip(stay, { checkIn: '2027-02-02', checkOut: '2027-02-05' })

    const created = calls.find((call) => call.method === 'POST' && call.path.endsWith('/trips'))
    expect(created?.body).toMatchObject({ destination: 'Lisbon', startDate: '2027-02-02', endDate: '2027-02-05' })
  })
})
