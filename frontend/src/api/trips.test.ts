import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from './client'
import {
  addItineraryItem,
  createTrip,
  deleteTrip,
  getTrip,
  getTrips,
  removeItineraryItem,
  reorderItineraryItems,
  updateItineraryItem,
  updateTrip,
} from './trips'

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: true, message: 'Success', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function tripResponse() {
  return {
    id: 12,
    title: 'Portugal trip',
    destination: 'Lisbon and Porto',
    startDate: '2027-03-14',
    endDate: '2027-03-19',
    days: [
      {
        id: 31,
        dayNumber: 1,
        dayDate: '2027-03-14',
        items: [
          {
            id: 51,
            itemType: 'ACTIVITY',
            bookingId: null,
            hotelId: null,
            activityId: null,
            title: 'Explore Lisbon',
            startTime: '09:00:00',
            notes: null,
            position: 0,
          },
        ],
      },
    ],
  }
}

describe('trips API', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it("lists the authenticated user's trips", async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([tripResponse()]))
    vi.stubGlobal('fetch', fetchMock)
    setToken('trip-token')

    await expect(getTrips()).resolves.toEqual([tripResponse()])

    expect(fetchMock).toHaveBeenCalledOnce()
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/trips')
    expect((fetchMock.mock.calls[0][1] as RequestInit).method).toBe('GET')
    expect((fetchMock.mock.calls[0][1] as RequestInit).headers).toMatchObject({
      Authorization: 'Bearer trip-token',
    })
  })

  it('gets one trip with its days and items', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(tripResponse()))
    vi.stubGlobal('fetch', fetchMock)

    await expect(getTrip(12)).resolves.toEqual(tripResponse())

    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/trips/12')
    expect((fetchMock.mock.calls[0][1] as RequestInit).method).toBe('GET')
  })

  it('creates and updates trips with the expected request fields', async () => {
    const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(jsonResponse(tripResponse())))
    vi.stubGlobal('fetch', fetchMock)
    const request = {
      title: 'Portugal trip',
      destination: 'Lisbon and Porto',
      startDate: '2027-03-14',
      endDate: '2027-03-19',
    }

    await createTrip(request)
    await updateTrip(12, request)

    const [createUrl, createOptions] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(createUrl).pathname).toBe('/api/v1/trips')
    expect(createOptions.method).toBe('POST')
    expect(JSON.parse(String(createOptions.body))).toEqual(request)

    const [updateUrl, updateOptions] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(updateUrl).pathname).toBe('/api/v1/trips/12')
    expect(updateOptions.method).toBe('PUT')
    expect(JSON.parse(String(updateOptions.body))).toEqual(request)
  })

  it('deletes a trip', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(null))
    vi.stubGlobal('fetch', fetchMock)

    await expect(deleteTrip(12)).resolves.toBeUndefined()

    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/trips/12')
    expect((fetchMock.mock.calls[0][1] as RequestInit).method).toBe('DELETE')
  })

  it('adds an item to a trip day', async () => {
    const item = tripResponse().days[0].items[0]
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(item, 201))
    vi.stubGlobal('fetch', fetchMock)
    const request = {
      itemType: 'ACTIVITY' as const,
      title: 'Explore Lisbon',
      startTime: '09:00:00',
      notes: 'Start in Alfama',
    }

    await expect(addItineraryItem(12, 1, request)).resolves.toEqual(item)

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12/days/1/items')
    expect(options.method).toBe('POST')
    expect(JSON.parse(String(options.body))).toEqual(request)
  })

  it('updates and removes an item on a trip day', async () => {
    const item = tripResponse().days[0].items[0]
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(item))
      .mockResolvedValueOnce(jsonResponse(null))
    vi.stubGlobal('fetch', fetchMock)
    const request = {
      itemType: 'ACTIVITY' as const,
      title: 'Visit the old town',
      startTime: '10:00:00',
    }

    await expect(updateItineraryItem(12, 1, 51, request)).resolves.toEqual(item)
    await expect(removeItineraryItem(12, 1, 51)).resolves.toBeUndefined()

    const [updateUrl, updateOptions] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(updateUrl).pathname).toBe('/api/v1/trips/12/days/1/items/51')
    expect(updateOptions.method).toBe('PUT')
    expect(JSON.parse(String(updateOptions.body))).toEqual(request)

    expect(new URL(String(fetchMock.mock.calls[1][0])).pathname).toBe(
      '/api/v1/trips/12/days/1/items/51',
    )
    expect((fetchMock.mock.calls[1][1] as RequestInit).method).toBe('DELETE')
  })

  it('reorders items on a trip day with the requested item ids', async () => {
    const items = tripResponse().days[0].items
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(items))
    vi.stubGlobal('fetch', fetchMock)

    await expect(reorderItineraryItems(12, 1, [51, 52])).resolves.toEqual(items)

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12/days/1/items/order')
    expect(options.method).toBe('PATCH')
    expect(JSON.parse(String(options.body))).toEqual({ itemIds: [51, 52] })
  })
})
