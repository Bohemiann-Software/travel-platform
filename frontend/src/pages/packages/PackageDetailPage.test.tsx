import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { PackageDetailPage } from './PackageDetailPage'
import type { PackageResponse } from '../../api/packages'

function packageItem(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days among Rome’s historic sights.',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'USD',
    ourRating: { average: 4.5, count: 2 },
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    departures: [{ departureDate: '2030-01-15', capacity: 20 }],
    hotels: [
      { hotelId: 7, name: 'Hotel del Corso', nights: 2 },
      { hotelId: 8, nights: 1 },
    ],
    activities: [
      { activityId: 9, name: 'Colosseum tour', city: 'Rome', durationMinutes: 90, dayNumber: 3 },
      { activityId: 4, name: 'Food walk', city: 'Rome', dayNumber: 2 },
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

function renderPage(url = '/packages/12') {
  window.localStorage.clear()
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/packages/:packageId" element={<PackageDetailPage />} />
            <Route path="/packages" element={<p>all packages page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function reviewResponse() {
  return {
    content: [
      {
        id: 101,
        rating: 5,
        comment: 'A wonderful city break.',
        authorName: 'Elif D.',
        hotelId: null,
        packageId: 12,
        status: 'PUBLISHED' as const,
        createdAt: '2026-06-01T10:00:00Z',
      },
      {
        id: 102,
        rating: 4,
        comment: 'Great value for Rome.',
        authorName: 'Mert A.',
        hotelId: null,
        packageId: 12,
        status: 'PUBLISHED' as const,
        createdAt: '2026-06-03T10:00:00Z',
      },
    ],
    page: 0,
    size: 5,
    totalElements: 0,
    totalPages: 0,
    rating: { average: 4.5, count: 2 },
  }
}

describe('PackageDetailPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('loads package details, named inclusions, rating and its currency', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(packageItem()))
      .mockResolvedValueOnce(jsonResponse(reviewResponse()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Rome in four days' })).toBeInTheDocument()
    expect(screen.getByText('Rome')).toBeInTheDocument()
    expect(screen.getByText(/4 days · 3 nights/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Choose a departure' })).toBeInTheDocument()
    const departureOption = screen.getByRole('radio', { name: /2030-01-15 · Maximum group size: 20/ })
    expect(departureOption).not.toBeChecked()
    await user.click(departureOption)
    expect(departureOption).toBeChecked()
    expect(screen.getByText('Departure · 2030-01-15')).toBeInTheDocument()
    expect(screen.getByText('Four days among Rome’s historic sights.')).toBeInTheDocument()

    const included = screen.getByRole('region', { name: 'What is included' })
    expect(within(included).getByText(/Flight IST → FCO/)).toBeInTheDocument()
    expect(within(included).getByText(/ITA Airways/)).toBeInTheDocument()
    expect(within(included).getByText('Hotel del Corso · 2 nights')).toBeInTheDocument()
    expect(within(included).getByText('Hotel reference #8 · 1 night')).toBeInTheDocument()
    expect(within(included).getByText('Day 2')).toBeInTheDocument()
    expect(within(included).getByText(/Food walk, Rome/)).toBeInTheDocument()
    expect(within(included).getByText('Day 3')).toBeInTheDocument()
    expect(within(included).getByText(/Colosseum tour, Rome · 90 min/)).toBeInTheDocument()

    const rail = screen.getByRole('complementary', { name: 'Your package' })
    expect(within(rail).getByText(/USD\s*612\.00/)).toBeInTheDocument()
    expect(await screen.findByText('A wonderful city break.')).toBeInTheDocument()
    expect(screen.getByLabelText('Average rating')).toHaveTextContent('4.5')
    expect(screen.getByRole('heading', { name: 'Reviews' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All packages' })).toHaveAttribute('href', '/packages')

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toBe('/api/v1/packages/12')
    const reviewsUrl = new URL(fetchMock.mock.calls[1][0] as string)
    expect(reviewsUrl.pathname).toBe('/api/v1/reviews')
    expect(reviewsUrl.searchParams.get('packageId')).toBe('12')
  })

  it('keeps booking disabled until reservations can verify remaining capacity', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(packageItem())))

    renderPage()

    expect(await screen.findByRole('button', { name: 'Book this package' })).toBeDisabled()
    expect(
      screen.getByText(/Booking is unavailable until the reservation system can verify remaining capacity/i),
    ).toBeInTheDocument()
  })

  it('shows the backend not-found message and a link back to packages', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(null, 404, 'Package not found with id: 999')),
    )

    renderPage('/packages/999')

    expect(await screen.findByText('Package not found with id: 999')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All packages' })).toHaveAttribute('href', '/packages')
  })

  it('does not request a package for an invalid route id', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/packages/not-a-number')

    expect(await screen.findByText('This package could not be found')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
