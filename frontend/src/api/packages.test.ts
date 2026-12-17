import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from './client'
import {
  createPackage,
  deletePackage,
  getPackageFlights,
  getPackageById,
  searchPackages,
  updatePackage,
} from './packages'
import type { PackageRequest, PackageResponse } from './packages'

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: status < 400, message: 'Success', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function packageResponse(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days in Rome',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'EUR',
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    flights: [{ flightId: 88, origin: 'IST', destination: 'FCO', airline: 'ITA Airways' }],
    departures: [{ departureDate: '2030-01-15', capacity: 20 }],
    hotels: [{ hotelId: 7, nights: 3 }],
    activities: [{ activityId: 9, dayNumber: 2 }],
    ...overrides,
  }
}

describe('packages API', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('uses the flight list and falls back to legacy single-flight fields', () => {
    const flights = [
      { flightId: null, origin: 'IST', destination: 'FCO', airline: 'ITA Airways' },
      { flightId: 42, origin: 'FCO', destination: 'IST', airline: null },
    ]

    expect(getPackageFlights(packageResponse({ flights }))).toEqual(flights)
    expect(
      getPackageFlights(
        packageResponse({ flights: [], flightOrigin: 'IST', flightDestination: 'FCO' }),
      ),
    ).toEqual([{ origin: 'IST', destination: 'FCO', airline: 'ITA Airways' }])
    expect(
      getPackageFlights(
        packageResponse({
          flights: [],
          flightOrigin: null,
          flightDestination: null,
          airline: null,
        }),
      ),
    ).toEqual([])
  })

  it('searches packages by destination and keyword without requiring a session', async () => {
    const packages = [packageResponse()]
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(packages))
    vi.stubGlobal('fetch', fetchMock)
    setToken('traveler-token')

    await expect(searchPackages({ destination: 'Rome', keyword: 'four days' })).resolves.toEqual(
      packages,
    )

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    const parsedUrl = new URL(url)
    expect(parsedUrl.pathname).toBe('/api/v1/packages')
    expect(parsedUrl.searchParams.get('destination')).toBe('Rome')
    expect(parsedUrl.searchParams.get('keyword')).toBe('four days')
    expect(options.method).toBe('GET')
    expect(options.headers).not.toHaveProperty('Authorization')
  })

  it('gets one package by id without requiring a session', async () => {
    const response = packageResponse()
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(response))
    vi.stubGlobal('fetch', fetchMock)

    await expect(getPackageById(12)).resolves.toEqual(response)

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/packages/12')
    expect(options.method).toBe('GET')
  })

  it('creates, updates, and deactivates packages using the admin API contract', async () => {
    const response = packageResponse()
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(response, 201))
      .mockResolvedValueOnce(jsonResponse({ ...response, title: 'Updated package' }))
      .mockResolvedValueOnce(jsonResponse(null))
    vi.stubGlobal('fetch', fetchMock)
    setToken('admin-token')

    const request: PackageRequest = {
      title: response.title,
      destination: response.destination,
      description: response.description,
      durationDays: response.durationDays,
      pricePerPerson: response.pricePerPerson,
      currency: response.currency,
      flightOrigin: response.flightOrigin,
      flightDestination: response.flightDestination,
      airline: response.airline,
      flights: response.flights,
      departures: response.departures ?? [],
      hotels: response.hotels,
      activities: response.activities,
    }

    await expect(createPackage(request)).resolves.toEqual(response)
    await expect(updatePackage(12, request)).resolves.toEqual({
      ...response,
      title: 'Updated package',
    })
    await expect(deletePackage(12)).resolves.toBeUndefined()

    expect(fetchMock).toHaveBeenCalledTimes(3)
    const [createUrl, createOptions] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(createUrl).pathname).toBe('/api/v1/packages')
    expect(createOptions.method).toBe('POST')
    expect(createOptions.headers).toMatchObject({
      Authorization: 'Bearer admin-token',
      'Content-Type': 'application/json',
    })
    expect(JSON.parse(String(createOptions.body))).toEqual(request)

    const [updateUrl, updateOptions] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(updateUrl).pathname).toBe('/api/v1/packages/12')
    expect(updateOptions.method).toBe('PUT')
    expect(JSON.parse(String(updateOptions.body))).toEqual(request)

    const [deleteUrl, deleteOptions] = fetchMock.mock.calls[2] as [string, RequestInit]
    expect(new URL(deleteUrl).pathname).toBe('/api/v1/packages/12')
    expect(deleteOptions.method).toBe('DELETE')
    expect(deleteOptions.headers).toMatchObject({ Authorization: 'Bearer admin-token' })
  })
})
