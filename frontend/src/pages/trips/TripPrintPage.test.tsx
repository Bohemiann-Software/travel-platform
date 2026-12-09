import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import type { TripResponse } from '../../api/trips'
import { TripPrintPage } from '../module-pages'

function trip(): TripResponse {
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
          {
            id: 51,
            itemType: 'HOTEL',
            bookingId: null,
            hotelId: 7,
            activityId: null,
            title: 'Hotel check-in',
            startTime: '08:30:00',
            notes: 'Leave bags at reception',
            position: 0,
          },
        ],
      },
      {
        id: 32,
        dayNumber: 2,
        dayDate: '2027-03-15',
        items: [
          {
            id: 53,
            itemType: 'ACTIVITY',
            bookingId: null,
            hotelId: null,
            activityId: null,
            title: 'Ribeira walking tour',
            startTime: '13:00:00',
            notes: null,
            position: 0,
          },
        ],
      },
    ],
  }
}

function jsonResponse(data: unknown): Response {
  return new Response(JSON.stringify({ success: true, message: 'Success', data }), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPrintPage() {
  return render(
    <MemoryRouter initialEntries={['/trips/12/print']}>
      <ToastProvider>
        <Routes>
          <Route path="/trips/:tripId/print" element={<TripPrintPage />} />
          <Route path="/trips/:tripId" element={<p>Trip planner</p>} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('TripPrintPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('loads and prints every day and itinerary item without planner controls', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(trip()))
    vi.stubGlobal('fetch', fetchMock)
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    const user = userEvent.setup()

    renderPrintPage()

    expect(await screen.findByRole('heading', { name: 'Lisbon and Porto' })).toBeInTheDocument()
    expect(screen.getByText('Hotel check-in')).toBeInTheDocument()
    expect(screen.getByText('Leave bags at reception')).toBeInTheDocument()
    expect(screen.getByText('Ribeira walking tour')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to itinerary' })).toHaveAttribute(
      'href',
      '/trips/12',
    )

    await user.click(screen.getByRole('button', { name: 'Print plan' }))
    expect(print).toHaveBeenCalledOnce()
    expect(screen.getByRole('button', { name: 'Print plan' })).toHaveClass('no-print')
    expect(new URL(String(fetchMock.mock.calls[0][0])).pathname).toBe('/api/v1/trips/12')
  })
})
