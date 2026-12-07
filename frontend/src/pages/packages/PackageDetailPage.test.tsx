import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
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
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    hotels: [
      { hotelId: 7, nights: 2 },
      { hotelId: 8, nights: 1 },
    ],
    activities: [
      { activityId: 9, dayNumber: 3 },
      { activityId: 4, dayNumber: 2 },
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
  return render(
    <MemoryRouter initialEntries={[url]}>
      <ToastProvider>
        <Routes>
          <Route path="/packages/:packageId" element={<PackageDetailPage />} />
          <Route path="/packages" element={<p>all packages page</p>} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('PackageDetailPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('loads the selected package and shows its included items and EUR price', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(packageItem()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Rome in four days' })).toBeInTheDocument()
    expect(screen.getByText('Rome')).toBeInTheDocument()
    expect(screen.getByText(/4 days · 3 nights/)).toBeInTheDocument()
    expect(screen.getByText('Four days among Rome’s historic sights.')).toBeInTheDocument()

    const included = screen.getByRole('region', { name: 'What is included' })
    expect(within(included).getByText(/Flight IST → FCO/)).toBeInTheDocument()
    expect(within(included).getByText(/ITA Airways/)).toBeInTheDocument()
    expect(within(included).getByText('Hotel reference #7 · 2 nights')).toBeInTheDocument()
    expect(within(included).getByText('Hotel reference #8 · 1 night')).toBeInTheDocument()
    expect(within(included).getByText('Day 2')).toBeInTheDocument()
    expect(within(included).getByText(/Activity reference #4/)).toBeInTheDocument()
    expect(within(included).getByText('Day 3')).toBeInTheDocument()
    expect(within(included).getByText(/Activity reference #9/)).toBeInTheDocument()

    const rail = screen.getByRole('complementary', { name: 'Your package' })
    expect(within(rail).getByText(/EUR\s*612\.00/)).toBeInTheDocument()
    expect(within(rail).queryByText(/USD/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All packages' })).toHaveAttribute('href', '/packages')

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toBe('/api/v1/packages/12')
  })

  it('explains that booking is not connected yet when the CTA is selected', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(packageItem())))
    const user = userEvent.setup()

    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Book this package' }))

    expect(
      await screen.findByText(/booking flow is not connected yet/i),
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
