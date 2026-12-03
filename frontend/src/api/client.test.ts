import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, api, getToken, request, setToken, UNAUTHORIZED_EVENT } from './client'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('api client', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('unwraps the data field of the ApiResponse envelope', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      jsonResponse({ success: true, message: 'Success', data: { status: 'UP' } }),
    )
    vi.stubGlobal('fetch', fetchMock)

    await expect(request<{ status: string }>('/health')).resolves.toEqual({ status: 'UP' })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('sends the stored token as a bearer header', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse({ success: true, message: 'Success', data: [] }))
    vi.stubGlobal('fetch', fetchMock)
    setToken('jwt-123')

    await api.get('/users')

    const headers = fetchMock.mock.calls[0][1].headers as Record<string, string>
    expect(headers.Authorization).toBe('Bearer jwt-123')
  })

  it('drops empty query parameters and keeps array values', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse({ success: true, message: 'Success', data: [] }))
    vi.stubGlobal('fetch', fetchMock)

    await api.get('/hotels/search', {
      query: { city: 'Istanbul', checkIn: '', amenities: ['WIFI', 'POOL'], page: 2 },
    })

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.searchParams.get('city')).toBe('Istanbul')
    expect(url.searchParams.has('checkIn')).toBe(false)
    expect(url.searchParams.getAll('amenities')).toEqual(['WIFI', 'POOL'])
    expect(url.searchParams.get('page')).toBe('2')
  })

  it('turns a validation response into field errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse(
          {
            success: false,
            message: 'Validation failed for one or more fields',
            data: { email: 'Email must be a valid email address' },
          },
          400,
        ),
      ),
    )

    await expect(api.post('/auth/register', {})).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      fieldErrors: { email: 'Email must be a valid email address' },
    })
  })

  it('clears the token and announces a rejected session on 401', async () => {
    setToken('expired-token')
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValue(jsonResponse({ success: false, message: 'Unauthorized', data: null }, 401)),
    )
    const listener = vi.fn()
    window.addEventListener(UNAUTHORIZED_EVENT, listener)

    await expect(api.get('/users/1')).rejects.toBeInstanceOf(ApiError)

    expect(getToken()).toBeNull()
    expect(listener).toHaveBeenCalledTimes(1)
    window.removeEventListener(UNAUTHORIZED_EVENT, listener)
  })

  it('reports an unreachable backend instead of leaking the fetch error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    await expect(api.get('/health')).rejects.toMatchObject({
      status: 0,
      message: 'The server could not be reached. Check your connection and try again.',
    })
  })
})
