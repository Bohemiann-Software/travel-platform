import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import type { ItineraryItemResponse, TripResponse } from '../../api/trips'
import { TripPlannerPage } from '../module-pages'

function itineraryItem(overrides: Partial<ItineraryItemResponse> = {}): ItineraryItemResponse {
  return {
    id: 51,
    itemType: 'HOTEL',
    bookingId: null,
    hotelId: null,
    activityId: null,
    title: 'Hotel check-in',
    startTime: '08:30:00',
    notes: 'Leave bags at reception',
    position: 0,
    ...overrides,
  }
}

function trip(overrides: Partial<TripResponse> = {}): TripResponse {
  return {
    id: 12,
    title: 'Lisbon and Porto',
    destination: 'Portugal',
    startDate: '2027-03-14',
    endDate: '2027-03-15',
    days: [
      {
        id: 31,
        dayNumber: 1,
        dayDate: '2027-03-14',
        items: [
          itineraryItem(),
          itineraryItem({
            id: 52,
            itemType: 'FLIGHT',
            bookingId: 101,
            title: 'LIS to OPO',
            startTime: '10:05:00',
            position: 1,
          }),
        ],
      },
      {
        id: 32,
        dayNumber: 2,
        dayDate: '2027-03-15',
        items: [
          itineraryItem({
            id: 53,
            itemType: 'ACTIVITY',
            title: 'Ribeira walking tour',
            startTime: '13:00:00',
          }),
        ],
      },
    ],
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPlanner(path = '/trips/12') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <ToastProvider>
        <Routes>
          <Route path="/trips/:tripId" element={<TripPlannerPage />} />
          <Route path="/trips/:tripId/print" element={<p>Print plan</p>} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('TripPlannerPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('loads the trip and switches between its dated days', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(trip()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()

    expect(await screen.findByRole('heading', { name: 'Lisbon and Porto' })).toBeInTheDocument()
    expect(screen.getByText('Hotel check-in')).toBeInTheDocument()
    expect(screen.getByText('LIS to OPO')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Day 1/ })).toHaveAttribute('aria-pressed', 'true')

    await user.click(screen.getByRole('button', { name: /Day 2/ }))
    expect(screen.getByText('Ribeira walking tour')).toBeInTheDocument()
    expect(screen.queryByText('Hotel check-in')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Day 2/ })).toHaveAttribute('aria-pressed', 'true')
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/trips/12')
  })

  it('shows a loading error and retries the trip request', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(null, 500, 'Itinerary service is unavailable'))
      .mockResolvedValueOnce(jsonResponse(trip()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Itinerary service is unavailable',
    )
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('heading', { name: 'Lisbon and Porto' })).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('adds an unlinked note as a titled activity item', async () => {
    const updatedTrip = trip({
      days: [
        {
          ...trip().days[0],
          items: [
            ...trip().days[0].items,
            itineraryItem({
              id: 54,
              itemType: 'ACTIVITY',
              title: 'Dinner by the river',
              startTime: null,
              notes: 'Try a local restaurant',
              position: 2,
            }),
          ],
        },
        trip().days[1],
      ],
    })
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(trip()))
      .mockResolvedValueOnce(jsonResponse(updatedTrip.days[0].items[2], 201))
      .mockResolvedValueOnce(jsonResponse(updatedTrip))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()
    await screen.findByRole('heading', { name: 'Lisbon and Porto' })
    await user.click(screen.getByRole('button', { name: 'Add note' }))
    const dialog = within(screen.getByRole('dialog', { name: 'Add a note' }))
    await user.type(dialog.getByRole('textbox', { name: /Item title/ }), 'Dinner by the river')
    await user.type(dialog.getByRole('textbox', { name: /Notes/ }), 'Try a local restaurant')
    await user.click(dialog.getByRole('button', { name: 'Save item' }))

    expect(await screen.findByText('Dinner by the river')).toBeInTheDocument()
    const [url, options] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12/days/1/items')
    expect(options.method).toBe('POST')
    expect(JSON.parse(String(options.body))).toEqual({
      itemType: 'ACTIVITY',
      title: 'Dinner by the river',
      notes: 'Try a local restaurant',
    })
  })

  it('updates an itinerary item while preserving its booking reference', async () => {
    const updatedTrip = trip({
      days: [
        {
          ...trip().days[0],
          items: [
            trip().days[0].items[0],
            itineraryItem({
              ...trip().days[0].items[1],
              title: 'LIS to OPO - revised',
              startTime: '11:30:00',
            }),
          ],
        },
        trip().days[1],
      ],
    })
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(trip()))
      .mockResolvedValueOnce(jsonResponse(updatedTrip.days[0].items[1]))
      .mockResolvedValueOnce(jsonResponse(updatedTrip))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()
    await screen.findByRole('heading', { name: 'Lisbon and Porto' })
    await user.click(screen.getByRole('button', { name: 'Edit LIS to OPO' }))
    const dialog = within(screen.getByRole('dialog', { name: 'Edit itinerary item' }))
    await user.clear(dialog.getByRole('textbox', { name: /Item title/ }))
    await user.type(dialog.getByRole('textbox', { name: /Item title/ }), 'LIS to OPO - revised')
    await user.clear(dialog.getByLabelText(/Start time/))
    await user.type(dialog.getByLabelText(/Start time/), '11:30')
    await user.click(dialog.getByRole('button', { name: 'Save item' }))

    expect(await screen.findByText('LIS to OPO - revised')).toBeInTheDocument()
    const [url, options] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12/days/1/items/52')
    expect(options.method).toBe('PUT')
    expect(JSON.parse(String(options.body))).toMatchObject({
      itemType: 'FLIGHT',
      bookingId: 101,
      title: 'LIS to OPO - revised',
      startTime: '11:30:00',
    })
  })

  it('requires confirmation before removing an item', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(trip()))
      .mockResolvedValueOnce(jsonResponse(null))
      .mockResolvedValueOnce(jsonResponse(trip({
        days: [
          { ...trip().days[0], items: [trip().days[0].items[1]] },
          trip().days[1],
        ],
      })))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()
    await screen.findByRole('heading', { name: 'Lisbon and Porto' })
    await user.click(screen.getByRole('button', { name: 'Remove Hotel check-in' }))
    expect(screen.getByRole('dialog', { name: 'Remove itinerary item?' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(fetchMock).toHaveBeenCalledOnce()

    await user.click(screen.getByRole('button', { name: 'Remove Hotel check-in' }))
    await user.click(screen.getByRole('button', { name: 'Remove item' }))
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3))
    expect(screen.queryByText('Hotel check-in')).not.toBeInTheDocument()
    expect(new URL(String(fetchMock.mock.calls[1][0])).pathname).toBe(
      '/api/v1/trips/12/days/1/items/51',
    )
    expect((fetchMock.mock.calls[1][1] as RequestInit).method).toBe('DELETE')
  })

  it('reorders every item on the active day and persists the new order', async () => {
    const reorderedTrip = trip({
      days: [
        {
          ...trip().days[0],
          items: [
            { ...trip().days[0].items[1], position: 0 },
            { ...trip().days[0].items[0], position: 1 },
          ],
        },
        trip().days[1],
      ],
    })
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(trip()))
      .mockResolvedValueOnce(jsonResponse(reorderedTrip.days[0].items))
      .mockResolvedValueOnce(jsonResponse(reorderedTrip))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPlanner()
    await screen.findByRole('heading', { name: 'Lisbon and Porto' })
    await user.click(screen.getByRole('button', { name: 'Move LIS to OPO up' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3))
    const [url, options] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12/days/1/items/order')
    expect(options.method).toBe('PATCH')
    expect(JSON.parse(String(options.body))).toEqual({ itemIds: [52, 51] })
    const orderedTitles = screen.getAllByRole('listitem').map((item) => item.textContent)
    expect(orderedTitles[0]).toContain('LIS to OPO')
    expect(orderedTitles[1]).toContain('Hotel check-in')
  })
})
