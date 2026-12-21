import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  cancelBooking,
  createBooking,
  getBooking,
  listBookings,
  previewCancellation,
} from './bookings'
import type { CreateBookingRequest } from './bookings'
import { setToken } from './client'

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: true, message: 'Success', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

/** Runs one call against a stubbed fetch and returns what was sent. */
async function sent(call: () => Promise<unknown>, data: unknown = {}) {
  const fetchMock = vi.fn().mockResolvedValue(jsonResponse(data))
  vi.stubGlobal('fetch', fetchMock)

  await expect(call()).resolves.toEqual(data)

  expect(fetchMock).toHaveBeenCalledOnce()
  const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
  return {
    path: new URL(url).pathname,
    method: init.method,
    headers: init.headers as Record<string, string>,
    body: init.body ? JSON.parse(String(init.body)) : undefined,
  }
}

describe('bookings API', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('booking-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('creates a booking with the whole request body', async () => {
    const request: CreateBookingRequest = {
      itemType: 'HOTEL',
      externalOfferId: 'offer-1',
      travelerCount: 2,
      serviceStartDate: '2026-12-20',
      serviceEndDate: '2026-12-23',
      totalAmount: 300,
      currency: 'EUR',
      snapshotDetails: { hotelName: 'Bosphorus Palace Hotel', nights: 3 },
    }

    const call = await sent(() => createBooking(request), { id: 7 })

    expect(call.method).toBe('POST')
    expect(call.path).toBe('/api/v1/bookings')
    expect(call.body).toEqual(request)
    expect(call.headers.Authorization).toBe('Bearer booking-token')
  })

  it('reads one booking', async () => {
    const call = await sent(() => getBooking(7), { id: 7 })

    expect(call.method).toBe('GET')
    expect(call.path).toBe('/api/v1/bookings/7')
    expect(call.headers.Authorization).toBe('Bearer booking-token')
  })

  it("lists the traveller's bookings", async () => {
    const call = await sent(() => listBookings(), [{ id: 7 }])

    expect(call.method).toBe('GET')
    expect(call.path).toBe('/api/v1/bookings')
    expect(call.headers.Authorization).toBe('Bearer booking-token')
  })

  it('cancels a booking', async () => {
    const call = await sent(() => cancelBooking(7), { id: 7, status: 'CANCELLED' })

    expect(call.method).toBe('POST')
    expect(call.path).toBe('/api/v1/bookings/7/cancel')
    expect(call.headers.Authorization).toBe('Bearer booking-token')
  })

  it('asks what cancelling a booking would do, without changing it', async () => {
    const answer = { cancellable: true, paid: true, refundAmount: 260, currency: 'EUR' }

    const call = await sent(() => previewCancellation(7), answer)

    expect(call.method).toBe('GET')
    expect(call.path).toBe('/api/v1/bookings/7/cancellation-preview')
    expect(call.headers.Authorization).toBe('Bearer booking-token')
  })
})
